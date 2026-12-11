// SPDX-License-Identifier: GPL-3.0-or-later
package com.jens.automation2;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.*;

/**
 * Verification tests for CodeQL security remediations:
 * Zip Slip, XXE, path traversal, shell metacharacter blocking, intent URI safety,
 * SSRF URL reconstruction & private IP rejection, and AES-256-GCM authenticated encryption.
 */
public class SecurityCodeqlFixesTest
{
	@Rule
	public TemporaryFolder tempFolder = new TemporaryFolder();

	@Test
	public void unzipVerified_extractsValidEntriesAndBlocksZipSlip() throws Exception
	{
		File zipFile = tempFolder.newFile("valid.zip");
		try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(zipFile)))
		{
			zos.putNextEntry(new ZipEntry("nested/hello.txt"));
			zos.write("safe-content".getBytes(StandardCharsets.UTF_8));
			zos.closeEntry();
		}

		File outDir = tempFolder.newFolder("out_valid");
		Miscellaneous.unzipVerified(zipFile.getAbsolutePath(), outDir.getAbsolutePath());
		File extracted = new File(outDir, "nested/hello.txt");
		assertTrue(extracted.isFile());

		File evilZip = tempFolder.newFile("evil.zip");
		try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(evilZip)))
		{
			zos.putNextEntry(new ZipEntry("../../escape.txt"));
			zos.write("pwn".getBytes(StandardCharsets.UTF_8));
			zos.closeEntry();
		}

		File outEvil = tempFolder.newFolder("out_evil");
		try
		{
			Miscellaneous.unzipVerified(evilZip.getAbsolutePath(), outEvil.getAbsolutePath());
			fail("Expected Zip Slip SecurityException");
		}
		catch (SecurityException expected)
		{
			assertFalse(new File(tempFolder.getRoot(), "escape.txt").exists());
		}
	}

	@Test
	public void getXmlTree_rejectsDoctypeXxe()
	{
		String xxe = "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><r>&xxe;</r>";
		try
		{
			Miscellaneous.getXmlTree(xxe);
			fail("Expected DOCTYPE rejection");
		}
		catch (Exception expected)
		{
			assertNotNull(expected.getMessage());
		}
	}

	@Test
	public void pathGuards_blockTraversalAndPrivateStores() throws Exception
	{
		File root = tempFolder.newFolder("media_root");
		File safeSound = new File(root, "chime.ogg");
		assertTrue(safeSound.createNewFile());

		assertNotNull(SecurityPathAndExecGuard.resolveSafeUserMediaFileWithRoots(
				Collections.singletonList(root), safeSound.getAbsolutePath()));

		assertNull(SecurityPathAndExecGuard.resolveSafeUserMediaFileWithRoots(
				Collections.singletonList(root), root.getAbsolutePath() + "/../media_root/chime.ogg"));

		File prefsDir = new File(root, "shared_prefs");
		assertTrue(prefsDir.mkdirs());
		File privatePref = new File(prefsDir, "secrets.xml");
		assertTrue(privatePref.createNewFile());
		assertNull(SecurityPathAndExecGuard.resolveSafeUserMediaFileWithRoots(
				Collections.singletonList(root), privatePref.getAbsolutePath()));

		File child = SecurityPathAndExecGuard.resolveSafeChildFile(root, "../../evil.xml", "fallback.bin");
		assertEquals(new File(root, "evil.xml").getCanonicalFile(), child.getCanonicalFile());
	}

	@Test
	public void executableAndArgsGuards_enforceAllowlistAndMetacharBlock() throws Exception
	{
		File binDir = tempFolder.newFolder("bin");
		File tool = new File(binDir, "tool");
		assertTrue(tool.createNewFile());

		assertNull(SecurityPathAndExecGuard.resolveSafeExecutableWithRoots(
				null, Collections.singletonList(binDir), tool.getAbsolutePath(), HardeningMode.PARANOID));
		assertNotNull(SecurityPathAndExecGuard.resolveSafeExecutableWithRoots(
				null, Collections.singletonList(binDir), tool.getAbsolutePath(), HardeningMode.HARDENED));

		List<String> okArgs = SecurityPathAndExecGuard.tokenizeAndValidateArgs("--flag \"hello world\" 42");
		assertNotNull(okArgs);
		assertEquals(3, okArgs.size());
		assertEquals("hello world", okArgs.get(1));

		assertNull(SecurityPathAndExecGuard.tokenizeAndValidateArgs("arg; rm -rf /"));
		assertNull(SecurityPathAndExecGuard.tokenizeAndValidateArgs("arg | cat /etc/passwd"));
		assertNull(SecurityPathAndExecGuard.tokenizeAndValidateArgs("$(whoami)"));
		assertNull(SecurityPathAndExecGuard.tokenizeAndValidateArgs("arg\nid"));

		String selfPkg = "io.github.guptha0.automation";
		assertFalse(SecurityPathAndExecGuard.isSafeExternalIntentUriString(selfPkg, "file:///data/data/io.github.guptha0.automation/shared_prefs/x.xml"));
		assertFalse(SecurityPathAndExecGuard.isSafeExternalIntentUriString(selfPkg, "content://io.github.guptha0.automation.fileprovider/cache/a.txt"));
		assertTrue(SecurityPathAndExecGuard.isSafeExternalIntentUriString(selfPkg, "https://example.org/docs"));
	}

	@Test
	public void bridgeAndNetGuard_reconstructLoopbackAndBlockPrivateIps() throws Exception
	{
		URL u1 = LocalBridgeAction.buildValidatedLoopbackUrl("http://127.0.0.1:5001/v3/screen?x=1");
		assertEquals("http://127.0.0.1:5001/v3/screen?x=1", u1.toString());

		URL u2 = LocalBridgeAction.buildValidatedLoopbackUrl("http://localhost:8080/status");
		assertEquals("http://localhost:8080/status", u2.toString());

		URL u3 = LocalBridgeAction.buildValidatedLoopbackUrl("http://[0:0:0:0:0:0:0:1]:5001/v3/handshake");
		assertEquals("http://[::1]:5001/v3/handshake", u3.toString());

		try
		{
			LocalBridgeAction.buildValidatedLoopbackUrl("https://127.0.0.1@evil.com/steal");
			fail("Expected rejection of userinfo SSRF bypass");
		}
		catch (SecurityException expected) {}

		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{(byte) 172, 16, 0, 1})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{(byte) 192, (byte) 168, 1, 1})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{(byte) 169, (byte) 254, (byte) 169, (byte) 254})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{100, 64, 0, 1})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{0, 0, 0, 0})));
		assertFalse(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{(byte) 0xfc, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1})));
		assertTrue(NetGuard.isPublicRoutableAddress(InetAddress.getByAddress(new byte[]{93, (byte) 184, (byte) 216, 34})));
	}

	@Test
	public void aesCrypt_usesAuthenticatedGcmWithUniqueSaltsAndIvs() throws Exception
	{
		String enc1 = AESCrypt.encrypt("passphrase-1", "https://example.org/hook?k=secret");
		String enc2 = AESCrypt.encrypt("passphrase-1", "https://example.org/hook?k=secret");
		assertTrue(enc1.startsWith("GCM1:"));
		assertTrue(enc2.startsWith("GCM1:"));
		assertNotEquals(enc1, enc2);
		assertEquals("https://example.org/hook?k=secret", AESCrypt.decrypt("passphrase-1", enc1));

		try
		{
			AESCrypt.decrypt("wrong-pass", enc1);
			fail("Expected authentication tag failure on wrong password");
		}
		catch (GeneralSecurityException expected) {}

		try
		{
			AESCrypt.encrypt(new SecretKeySpec(new byte[32], "AES"), new byte[12], new byte[]{1, 2, 3});
			fail("Expected rejection of all-zero static IV");
		}
		catch (GeneralSecurityException expected) {}
	}
}
