package org.geometerplus.android.fbreader.error;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowToast;

import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.crash.FixBooksDirectoryActivity;
import org.geometerplus.android.fbreader.crash.MissingNativeLibraryActivity;
import org.geometerplus.zlibrary.text.model.CachedCharStorageException;
import org.geometerplus.zlibrary.ui.android.R;
import org.geometerplus.zlibrary.ui.android.error.BugReportActivity;
import org.geometerplus.zlibrary.ui.android.error.CrashReportFormatter;
import org.geometerplus.zlibrary.ui.android.error.CrashReportHistory;
import org.geometerplus.zlibrary.ui.android.error.ErrorKeys;
import org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Automated verification for T26 (F-OBS-03, F-OBS-05):
 * 1. Application-level UncaughtExceptionHandler installation & intent flag/metadata propagation.
 * 2. CrashReportFormatter metadata completeness & typo/brand-hardcode removal.
 * 3. BugReportActivity, BookReadingErrorActivity, MissingNativeLibraryActivity, FixBooksDirectoryActivity
 *    diagnostic report routing & ActivityNotFoundException -> chooser/clipboard fallback.
 * 4. Zero-permission bounded (64 KB) CrashReportHistory persistence & ApplicationExitInfo safety.
 */
@RunWith(RobolectricTestRunner.class)
public class CrashReportingTest {

	private Application app;

	@Before
	public void setUp() {
		app = ApplicationProvider.getApplicationContext();
		final File lastCrash = CrashReportHistory.getLastCrashFile(app);
		if (lastCrash != null && lastCrash.exists()) {
			//noinspection ResultOfMethodCallIgnored
			lastCrash.delete();
		}
	}

	@Test
	public void applicationInstallsUncaughtExceptionHandler() {
		final Thread.UncaughtExceptionHandler handler = Thread.getDefaultUncaughtExceptionHandler();
		assertNotNull("ZLAndroidApplication.onCreate() must install UncaughtExceptionHandler", handler);
		assertTrue(
			"Default handler should be FBReader UncaughtExceptionHandler, got: " + handler.getClass().getName(),
			handler instanceof UncaughtExceptionHandler
		);
	}

	@Test
	public void formatterIncludesAllRequiredMetadataAndUsesDynamicAppLabel() {
		final String customLabel = "OrthodoxTestApp";
		final Context labeledContext = new ContextWrapper(app) {
			@Override
			public android.content.pm.ApplicationInfo getApplicationInfo() {
				final android.content.pm.ApplicationInfo copy =
					new android.content.pm.ApplicationInfo(super.getApplicationInfo());
				copy.nonLocalizedLabel = customLabel;
				copy.labelRes = 0;
				return copy;
			}
		};

		final String sampleTrace = "java.lang.IllegalStateException: Boom\n\tat Foo.bar(Foo.java:42)";
		final String report = CrashReportFormatter.formatReport(
			labeledContext,
			sampleTrace,
			"org.fbreader.open",
			"ReaderWorker-1",
			"2027-01-02T15:00:00Z"
		);

		assertTrue(report.contains("App: " + customLabel));
		assertTrue(report.contains("Package: " + app.getPackageName()));
		assertTrue(report.contains("Version: "));
		assertTrue(report.contains("Manufacturer: " + Build.MANUFACTURER));
		assertTrue(report.contains("Model: " + Build.MODEL));
		assertTrue(report.contains("Device: " + Build.DEVICE));
		assertTrue(report.contains("Product: " + Build.PRODUCT));
		assertTrue(report.contains("SDK " + Build.VERSION.SDK_INT));
		assertTrue(report.contains("ABIs: " + Arrays.toString(Build.SUPPORTED_ABIS)));
		assertTrue(report.contains("Process: org.fbreader.open"));
		assertTrue(report.contains("Thread: ReaderWorker-1"));
		assertTrue(report.contains("Timestamp (UTC): 2027-01-02T15:00:00Z"));
		assertTrue(report.contains(sampleTrace));

		final String headline = CrashReportFormatter.formatCrashHeadline(labeledContext);
		assertTrue("Headline must use dynamic app label", headline.startsWith(customLabel));
		assertTrue("Headline must fix spelling to 'has crashed'", headline.contains("has crashed"));
		assertFalse("Headline must not contain typo 'crached'", headline.contains("crached"));
		assertFalse("Headline must not hardcode 'FBReader' when app label differs", headline.contains("FBReader"));

		final String subject = CrashReportFormatter.formatSubject(labeledContext, "exception report");
		assertTrue(subject.startsWith(customLabel));
		assertFalse(subject.contains("FBReader"));
	}

	@Test
	public void uncaughtHandlerAttachesStacktraceAndFlagsForAllCrashRoutes() {
		final UncaughtExceptionHandler appHandler = new UncaughtExceptionHandler(app);

		for (Throwable ex : new Throwable[] {
			new UnsatisfiedLinkError("libNativeFormats-v4.so missing"),
			new ExceptionInInitializerError(new RuntimeException("init failed")),
			new CachedCharStorageException("cache unwritable")
		}) {
			final Intent crashIntent = appHandler.buildCrashIntent(
				ex, "TRACE_BODY", "org.fbreader.open", "main", "2027-01-02T15:01:00Z"
			);
			assertEquals(FBReaderIntents.Action.CRASH, crashIntent.getAction());
			assertEquals(FBReaderIntents.DEFAULT_PACKAGE, crashIntent.getPackage());
			assertEquals("TRACE_BODY", crashIntent.getStringExtra(ErrorKeys.STACKTRACE));
			assertEquals("org.fbreader.open", crashIntent.getStringExtra(ErrorKeys.PROCESS_NAME));
			assertEquals("main", crashIntent.getStringExtra(ErrorKeys.THREAD_NAME));
			assertEquals("2027-01-02T15:01:00Z", crashIntent.getStringExtra(ErrorKeys.TIMESTAMP_UTC));
			assertTrue(
				"Application context must add FLAG_ACTIVITY_NEW_TASK",
				(crashIntent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0
			);
			assertTrue(
				"Application context must add FLAG_ACTIVITY_CLEAR_TASK",
				(crashIntent.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0
			);
		}

		final Intent fallback = appHandler.buildFallbackBugReportIntent(
			"TRACE_BODY", "org.fbreader.open", "bg-thread", "2027-01-02T15:01:00Z"
		);
		assertEquals("TRACE_BODY", fallback.getStringExtra(ErrorKeys.STACKTRACE));
		assertEquals("bg-thread", fallback.getStringExtra(ErrorKeys.THREAD_NAME));
		assertTrue((fallback.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);

		final Activity activity = Robolectric.buildActivity(Activity.class).create().get();
		final UncaughtExceptionHandler activityHandler = new UncaughtExceptionHandler(activity);
		final Intent activityCrashIntent = activityHandler.buildCrashIntent(
			new UnsatisfiedLinkError("missing"), "TRACE_ACT", "org.fbreader.open", "main", "2027-01-02T15:02:00Z"
		);
		assertEquals(0, activityCrashIntent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK);
	}

	@Test
	public void sendOrCopyReportFallsBackToChooserAndClipboardOnActivityNotFound() {
		// Case 1: email client missing (message/rfc822 throws) -> falls back to ACTION_CHOOSER (text/plain)
		final Intent[] capturedChooser = new Intent[1];
		final Context chooserOnlyContext = new ContextWrapper(app) {
			@Override
			public void startActivity(Intent intent) {
				if ("message/rfc822".equals(intent.getType())) {
					throw new ActivityNotFoundException("No email client");
				}
				capturedChooser[0] = intent;
			}
		};
		assertTrue(CrashReportFormatter.sendOrCopyReport(chooserOnlyContext, "Subject 1", "Body 1"));
		assertNotNull("Chooser intent should be started", capturedChooser[0]);
		assertEquals(Intent.ACTION_CHOOSER, capturedChooser[0].getAction());

		// Case 2: neither email nor share target exists -> copies to ClipboardManager and shows Toast
		final Context noAppsContext = new ContextWrapper(app) {
			@Override
			public void startActivity(Intent intent) {
				throw new ActivityNotFoundException("No handler at all");
			}
		};
		assertFalse(CrashReportFormatter.sendOrCopyReport(noAppsContext, "Subject 2", "Body 2 Clipboard"));
		final ClipboardManager clipboard =
			(ClipboardManager)app.getSystemService(Context.CLIPBOARD_SERVICE);
		assertNotNull(clipboard);
		assertNotNull(clipboard.getPrimaryClip());
		assertEquals("Body 2 Clipboard", clipboard.getPrimaryClip().getItemAt(0).getText().toString());
		assertNotNull(ShadowToast.getLatestToast());
	}

	@Test
	public void bugReportAndBookReadingErrorActivitiesFormatReportsAndHandleMissingEmailClient() {
		final Intent bugIntent = new Intent(app, BugReportActivity.class);
		bugIntent.putExtra(ErrorKeys.STACKTRACE, "java.lang.RuntimeException: CrashUnit");
		bugIntent.putExtra(ErrorKeys.THREAD_NAME, "TestThread");

		final ActivityController<BugReportActivity> bugCtrl =
			Robolectric.buildActivity(BugReportActivity.class, bugIntent).create().start().resume();
		final BugReportActivity bugActivity = bugCtrl.get();
		final TextView reportView = bugActivity.findViewById(org.fbreader.common.R.id.report_text);
		final String displayed = reportView.getText().toString();
		assertTrue(displayed.contains("has crashed"));
		assertFalse(displayed.contains("crached"));
		assertTrue(displayed.contains("SDK " + Build.VERSION.SDK_INT));
		assertTrue(displayed.contains("Thread: TestThread"));
		assertTrue(displayed.contains("java.lang.RuntimeException: CrashUnit"));

		// Clicking Send Report starts ACTION_SEND without throwing
		bugActivity.findViewById(org.fbreader.common.R.id.send_report).performClick();
		final Intent sentBug = Shadows.shadowOf(bugActivity).getNextStartedActivity();
		assertNotNull(sentBug);
		assertEquals(Intent.ACTION_SEND, sentBug.getAction());
		assertTrue(sentBug.getStringExtra(Intent.EXTRA_TEXT).contains("SDK " + Build.VERSION.SDK_INT));
		assertTrue(bugActivity.isFinishing());

		// BookReadingErrorActivity formats full diagnostic metadata in EXTRA_TEXT
		final Intent readErrIntent = new Intent(app, BookReadingErrorActivity.class);
		readErrIntent.putExtra(ErrorKeys.MESSAGE, "Corrupted EPUB");
		readErrIntent.putExtra(ErrorKeys.STACKTRACE, "BookReadingException: bad zip");
		final ActivityController<BookReadingErrorActivity> errCtrl =
			Robolectric.buildActivity(BookReadingErrorActivity.class, readErrIntent).create().start().resume();
		final BookReadingErrorActivity errActivity = errCtrl.get();
		errActivity.findViewById(R.id.ok_button).performClick();
		final Intent sentErr = Shadows.shadowOf(errActivity).getNextStartedActivity();
		assertNotNull(sentErr);
		final String errBody = sentErr.getStringExtra(Intent.EXTRA_TEXT);
		assertNotNull(errBody);
		assertTrue(errBody.contains("SDK " + Build.VERSION.SDK_INT));
		assertTrue(errBody.contains("ABIs: "));
		assertTrue(errBody.contains("BookReadingException: bad zip"));
	}

	@Test
	public void crashActivitiesExposeReportActionWhenStacktracePresent() {
		final Intent nativeIntent = new Intent(app, MissingNativeLibraryActivity.class);
		nativeIntent.putExtra(ErrorKeys.STACKTRACE, "UnsatisfiedLinkError: libNativeFormats-v4.so");
		final MissingNativeLibraryActivity nativeAct =
			Robolectric.buildActivity(MissingNativeLibraryActivity.class, nativeIntent).create().start().resume().get();
		final Button reportBtn = nativeAct.findViewById(R.id.cancel_button);
		assertEquals(View.VISIBLE, reportBtn.getVisibility());
		reportBtn.performClick();
		final Intent forwardedNative = Shadows.shadowOf(nativeAct).getNextStartedActivity();
		assertNotNull(forwardedNative);
		assertEquals(BugReportActivity.class.getName(), forwardedNative.getComponent().getClassName());
		assertEquals("UnsatisfiedLinkError: libNativeFormats-v4.so", forwardedNative.getStringExtra(ErrorKeys.STACKTRACE));

		final Intent fixIntent = new Intent(app, FixBooksDirectoryActivity.class);
		fixIntent.putExtra(ErrorKeys.STACKTRACE, "CachedCharStorageException: read-only");
		final FixBooksDirectoryActivity fixAct =
			Robolectric.buildActivity(FixBooksDirectoryActivity.class, fixIntent).create().start().resume().get();
		final Button fixReportBtn = fixAct.findViewById(R.id.books_directory_fix_send_report);
		assertEquals(View.VISIBLE, fixReportBtn.getVisibility());
		fixReportBtn.performClick();
		final Intent forwardedFix = Shadows.shadowOf(fixAct).getNextStartedActivity();
		assertNotNull(forwardedFix);
		assertEquals(BugReportActivity.class.getName(), forwardedFix.getComponent().getClassName());
		assertEquals("CachedCharStorageException: read-only", forwardedFix.getStringExtra(ErrorKeys.STACKTRACE));
	}

	@Test
	public void crashReportHistoryEnforces64KbCapAndReadsSafely() {
		final StringBuilder oversized = new StringBuilder(100_000);
		for (int i = 0; i < 10_000; i++) {
			oversized.append("line ").append(i).append(": ăâîșț\n");
		}
		assertTrue(oversized.toString().getBytes(StandardCharsets.UTF_8).length > CrashReportHistory.MAX_REPORT_BYTES);

		assertTrue(CrashReportHistory.saveLastCrashReport(app, oversized.toString()));
		final File savedFile = CrashReportHistory.getLastCrashFile(app);
		assertNotNull(savedFile);
		assertTrue(savedFile.isFile());
		assertTrue(
			"last_crash_report.txt must be capped at 64 KB, got " + savedFile.length(),
			savedFile.length() <= CrashReportHistory.MAX_REPORT_BYTES
		);

		final String readBack = CrashReportHistory.readLastCrashReport(app);
		assertNotNull(readBack);
		assertTrue(readBack.startsWith("line 0: ăâîșț"));
		assertTrue(readBack.contains("[truncated to 64 KB]"));

		final String summary = CrashReportHistory.buildDiagnosticSummary(app, 5);
		assertTrue(summary.contains("Last Uncaught Java Crash Report"));
		assertTrue(summary.contains("line 0: ăâîșț"));
	}
}
