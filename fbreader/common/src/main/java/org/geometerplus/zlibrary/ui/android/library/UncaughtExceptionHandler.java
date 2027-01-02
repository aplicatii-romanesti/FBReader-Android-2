/*
 * Copyright (C) 2007-2017 FBReader.ORG Limited <contact@fbreader.org>
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA
 * 02110-1301, USA.
 */

package org.geometerplus.zlibrary.ui.android.library;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Locale;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Process;
import android.util.Log;

import org.geometerplus.zlibrary.ui.android.error.BugReportActivity;
import org.geometerplus.zlibrary.ui.android.error.CrashReportFormatter;
import org.geometerplus.zlibrary.ui.android.error.CrashReportHistory;
import org.geometerplus.zlibrary.ui.android.error.ErrorKeys;
import org.geometerplus.android.fbreader.api.FBReaderIntents;

public class UncaughtExceptionHandler implements java.lang.Thread.UncaughtExceptionHandler {
	private static final String TAG = "FBReaderCrash";
	private final Context myContext;

	public UncaughtExceptionHandler(Context context) {
		myContext = context;
	}

	public Intent buildCrashIntent(
		Throwable exception,
		String stackTrace,
		String processName,
		String threadName,
		String timestampUtc
	) {
		final Intent intent = new Intent(
			FBReaderIntents.Action.CRASH,
			// FBReader-Android-2: lowercase scheme to match lowercase AndroidManifest intent-filter
			new Uri.Builder().scheme(exception.getClass().getSimpleName().toLowerCase(Locale.ROOT)).build()
		);
		intent.setPackage(FBReaderIntents.DEFAULT_PACKAGE);
		attachDiagnostics(intent, stackTrace, processName, threadName, timestampUtc);
		if (!(myContext instanceof Activity)) {
			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
		}
		return intent;
	}

	public Intent buildFallbackBugReportIntent(
		String stackTrace,
		String processName,
		String threadName,
		String timestampUtc
	) {
		final Intent intent = new Intent(myContext, BugReportActivity.class);
		attachDiagnostics(intent, stackTrace, processName, threadName, timestampUtc);
		if (!(myContext instanceof Activity)) {
			intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
		}
		return intent;
	}

	private static void attachDiagnostics(
		Intent intent,
		String stackTrace,
		String processName,
		String threadName,
		String timestampUtc
	) {
		intent.putExtra(ErrorKeys.STACKTRACE, stackTrace);
		intent.putExtra(ErrorKeys.PROCESS_NAME, processName);
		intent.putExtra(ErrorKeys.THREAD_NAME, threadName);
		intent.putExtra(ErrorKeys.TIMESTAMP_UTC, timestampUtc);
	}

	@Override
	public void uncaughtException(Thread thread, Throwable exception) {
		final String threadName = thread != null ? thread.getName() : "unknown";
		final String processName = CrashReportFormatter.resolveProcessName();
		final String timestampUtc = CrashReportFormatter.currentUtcIsoTimestamp();
		final StringWriter stackTraceWriter = new StringWriter();
		exception.printStackTrace(new PrintWriter(stackTraceWriter));
		final String stackTrace = stackTraceWriter.toString();

		Log.e(TAG, "Uncaught exception on thread " + threadName + " (process " + processName + ")", exception);

		try {
			final String formatted = CrashReportFormatter.formatReport(
				myContext, stackTrace, processName, threadName, timestampUtc
			);
			CrashReportHistory.saveLastCrashReport(myContext, formatted);
		} catch (Throwable t) {
			Log.w(TAG, "Failed to persist formatted crash report", t);
		}

		final Intent intent = buildCrashIntent(exception, stackTrace, processName, threadName, timestampUtc);
		try {
			myContext.startActivity(intent);
		} catch (ActivityNotFoundException e) {
			try {
				myContext.startActivity(
					buildFallbackBugReportIntent(stackTrace, processName, threadName, timestampUtc)
				);
			} catch (Throwable fallbackErr) {
				Log.e(TAG, "Failed to launch BugReportActivity", fallbackErr);
			}
		}

		if (myContext instanceof Activity) {
			((Activity)myContext).finish();
		}

		Process.killProcess(Process.myPid());
		System.exit(10);
	}
}
