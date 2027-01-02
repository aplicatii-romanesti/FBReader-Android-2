package org.geometerplus.android.fbreader;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import android.content.Context;
import android.content.pm.PackageInfo;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Verifies versionName -> monotonic Play Store versionCode formula and Android 16+ (SDK 36)
 * baseline invariants (ADR-0005, T03).
 */
@RunWith(RobolectricTestRunner.class)
public class VersionCodeAndAbiContractTest {

	@Test
	public void versionCodeMatchesMonotonicPlayStoreFormulaAndSdk36Floor() throws Exception {
		final Context context = ApplicationProvider.getApplicationContext();
		final PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);

		final File versionFile = new File("VERSION");
		assertTrue("fbreader/app/VERSION must exist (cwd=" + new File(".").getAbsolutePath() + ")", versionFile.isFile());
		final String rawVersion = new String(Files.readAllBytes(versionFile.toPath()), StandardCharsets.UTF_8).trim();
		final String[] parts = rawVersion.split("\\.");
		assertEquals("Expected X.Y.Z version format in VERSION", 3, parts.length);

		final long expectedBase =
			Long.parseLong(parts[0]) * 1_000_000L
			+ Long.parseLong(parts[1]) * 10_000L
			+ Long.parseLong(parts[2]) * 100L;
		final long expectedVersionCode = expectedBase + 10L + 1L; // fat abiCode = 1

		assertEquals("versionCode must remain monotonic across 64-bit ABI cleanup",
			expectedVersionCode, info.getLongVersionCode());
		assertTrue("minSdkVersion must be >= 36 (Android 16+ baseline)",
			info.applicationInfo.minSdkVersion >= 36);
		assertTrue("targetSdkVersion must be >= 36",
			info.applicationInfo.targetSdkVersion >= 36);
	}
}
