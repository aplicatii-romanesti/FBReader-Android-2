package org.geometerplus.android.fbreader;

import java.io.File;
import java.util.List;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import org.geometerplus.fbreader.book.SerializerUtil;
import org.geometerplus.zlibrary.ui.android.error.CrashReportFormatter;
import org.geometerplus.zlibrary.ui.android.error.CrashReportHistory;
import org.geometerplus.zlibrary.ui.android.error.ErrorKeys;
import org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Connected-device instrumentation verification for Epic 6 (T25, T26, T27):
 * <ul>
 *   <li>Application-level {@link UncaughtExceptionHandler} installed on real ART process.</li>
 *   <li>Zero-permission {@link CrashReportHistory} 64 KB bounded persistence &amp; OS {@code ApplicationExitInfo} query.</li>
 *   <li>{@code BookReadingErrorActivity} renders full diagnostic metadata cleanly on device.</li>
 *   <li>{@link SerializerUtil#deserializeBookQuery(String)} handles malformed XML cleanly via structured {@code Log.w} on ART Expat.</li>
 * </ul>
 */
@RunWith(AndroidJUnit4.class)
public class Epic6ObservabilityAndCrashDiagnosticsAndroidTest {

	@Test
	public void appCrashHandlerHistoryAndApplicationExitInfoWorkOnDevice() {
		final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

		final Thread.UncaughtExceptionHandler handler = Thread.getDefaultUncaughtExceptionHandler();
		assertNotNull("ZLAndroidApplication must install UncaughtExceptionHandler", handler);
		assertTrue(
			"Expected FBReader UncaughtExceptionHandler, got: " + handler.getClass().getName(),
			handler instanceof UncaughtExceptionHandler
		);

		final String formatted = CrashReportFormatter.formatReport(
			context,
			"java.lang.IllegalStateException: DeviceSmoke",
			CrashReportFormatter.resolveProcessName(),
			Thread.currentThread().getName(),
			CrashReportFormatter.currentUtcIsoTimestamp()
		);
		assertTrue(formatted.contains("SDK " + Build.VERSION.SDK_INT));
		assertTrue(formatted.contains("ABIs: "));
		assertTrue(formatted.contains("DeviceSmoke"));

		assertTrue(CrashReportHistory.saveLastCrashReport(context, formatted));
		final File file = CrashReportHistory.getLastCrashFile(context);
		assertNotNull(file);
		assertTrue(file.isFile());
		assertTrue(file.length() <= CrashReportHistory.MAX_REPORT_BYTES);

		final String readBack = CrashReportHistory.readLastCrashReport(context);
		assertNotNull(readBack);
		assertTrue(readBack.contains("DeviceSmoke"));

		// Real Android OS ApplicationExitInfo query (zero permissions required)
		final List<String> exits = CrashReportHistory.getRecentExitSummaries(context, 5);
		assertNotNull(exits);

		final String summary = CrashReportHistory.buildDiagnosticSummary(context, 5);
		assertTrue(summary.contains("Last Uncaught Java Crash Report"));
		assertTrue(summary.contains("DeviceSmoke"));

		// Clean up test artifact
		//noinspection ResultOfMethodCallIgnored
		file.delete();
	}

	@Test
	public void xmlSerializerHandlesMalformedXmlGracefullyOnArt() {
		assertNull(SerializerUtil.deserializeBookQuery("<not-valid-xml"));
		assertNull(SerializerUtil.deserializeBookmark("<broken-bookmark"));
	}

	@Test
	public void bookReadingErrorActivityLaunchesAndFormatsReportOnDevice() {
		final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
		final Intent intent = new Intent(context, org.geometerplus.android.fbreader.error.BookReadingErrorActivity.class);
		intent.putExtra(ErrorKeys.MESSAGE, "Simulated EPUB error");
		intent.putExtra(ErrorKeys.STACKTRACE, "java.lang.RuntimeException: OnDeviceBookReadingError");
		intent.putExtra(ErrorKeys.THREAD_NAME, "InstrumentationThread");

		try (ActivityScenario<org.geometerplus.android.fbreader.error.BookReadingErrorActivity> scenario =
				ActivityScenario.launch(intent)) {
			scenario.onActivity(activity -> {
				final TextView tv = activity.findViewById(org.geometerplus.zlibrary.ui.android.R.id.simple_dialog_text);
				assertNotNull(tv);
				assertTrue(tv.getText().toString().contains("Simulated EPUB error"));

				final String formatted = CrashReportFormatter.formatReportFromIntent(activity, activity.getIntent());
				assertTrue(formatted.contains("SDK " + Build.VERSION.SDK_INT));
				assertTrue(formatted.contains("ABIs: "));
				assertTrue(formatted.contains("Thread: InstrumentationThread"));
				assertTrue(formatted.contains("OnDeviceBookReadingError"));
				assertFalse(CrashReportFormatter.formatCrashHeadline(activity).contains("crached"));
			});
		}
	}
}
