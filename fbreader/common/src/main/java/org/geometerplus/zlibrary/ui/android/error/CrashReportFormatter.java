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

package org.geometerplus.zlibrary.ui.android.error;

import java.time.Instant;
import java.util.Arrays;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;

import org.geometerplus.fbreader.BrandConfig;

/**
 * Formats and dispatches zero-permission local crash & diagnostic reports (T26 / F-OBS-03, F-OBS-05).
 */
public final class CrashReportFormatter {
	private CrashReportFormatter() {
	}

	public static String resolveAppLabel(Context context) {
		try {
			final PackageManager pm = context.getPackageManager();
			if (pm != null && context.getApplicationInfo() != null) {
				final CharSequence label = context.getApplicationInfo().loadLabel(pm);
				if (label != null) {
					final String trimmed = label.toString().trim();
					if (!trimmed.isEmpty()) {
						return trimmed;
					}
				}
			}
		} catch (Exception ignored) {
			// Fall back to package name below
		}
		final String pkg = context.getPackageName();
		return pkg != null && !pkg.isEmpty() ? pkg : "Application";
	}

	public static String resolveProcessName() {
		try {
			final String name = Application.getProcessName();
			if (name != null && !name.isEmpty()) {
				return name;
			}
		} catch (Throwable ignored) {
			// Robolectric / host JVM fallback
		}
		return "unknown";
	}

	public static String currentUtcIsoTimestamp() {
		return Instant.now().toString();
	}

	public static String formatCrashHeadline(Context context) {
		final String appLabel = resolveAppLabel(context);
		final String version = new ErrorUtil(context).getVersionName();
		final String versionSuffix = version.isEmpty() ? "" : " " + version;
		return appLabel + versionSuffix + " has crashed. You can send the report to developers.";
	}

	public static String formatSubject(Context context, String reportKind) {
		final String appLabel = resolveAppLabel(context);
		final String version = new ErrorUtil(context).getVersionName();
		final String versionSuffix = version.isEmpty() ? "" : " " + version;
		return appLabel + versionSuffix + " " + reportKind;
	}

	public static String formatReportFromIntent(Context context, Intent intent) {
		final String stackTrace = intent != null ? intent.getStringExtra(ErrorKeys.STACKTRACE) : null;
		final String processName = intent != null ? intent.getStringExtra(ErrorKeys.PROCESS_NAME) : null;
		final String threadName = intent != null ? intent.getStringExtra(ErrorKeys.THREAD_NAME) : null;
		final String timestampUtc = intent != null ? intent.getStringExtra(ErrorKeys.TIMESTAMP_UTC) : null;
		return formatReport(context, stackTrace, processName, threadName, timestampUtc);
	}

	public static String formatReport(
		Context context,
		String stackTrace,
		String processName,
		String threadName,
		String timestampUtc
	) {
		final String appLabel = resolveAppLabel(context);
		final String version = new ErrorUtil(context).getVersionName();
		final String effectiveProcess = (processName != null && !processName.isEmpty())
			? processName
			: resolveProcessName();
		final String effectiveThread = (threadName != null && !threadName.isEmpty())
			? threadName
			: Thread.currentThread().getName();
		final String effectiveTimestamp = (timestampUtc != null && !timestampUtc.isEmpty())
			? timestampUtc
			: currentUtcIsoTimestamp();
		final String abis = Build.SUPPORTED_ABIS != null ? Arrays.toString(Build.SUPPORTED_ABIS) : "[]";

		final StringBuilder sb = new StringBuilder(1024);
		sb.append("App: ").append(appLabel).append('\n');
		sb.append("Package: ").append(context.getPackageName()).append('\n');
		sb.append("Version: ").append(version).append('\n');
		sb.append("Manufacturer: ").append(Build.MANUFACTURER).append('\n');
		sb.append("Model: ").append(Build.MODEL).append('\n');
		sb.append("Device: ").append(Build.DEVICE).append('\n');
		sb.append("Product: ").append(Build.PRODUCT).append('\n');
		sb.append("Android: ").append(Build.VERSION.RELEASE)
			.append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
		sb.append("ABIs: ").append(abis).append('\n');
		sb.append("Process: ").append(effectiveProcess).append('\n');
		sb.append("Thread: ").append(effectiveThread).append('\n');
		sb.append("Timestamp (UTC): ").append(effectiveTimestamp).append("\n\n");
		if (stackTrace != null && !stackTrace.isEmpty()) {
			sb.append(stackTrace);
		} else {
			sb.append("(no stack trace available)");
		}
		return sb.toString();
	}

	/**
	 * Attempts to send the report via email client, falls back to generic text/plain share chooser,
	 * and finally copies the report to the system clipboard with a Toast notification if no target exists.
	 *
	 * @return {@code true} if an external email/share activity was launched, {@code false} if copied to clipboard.
	 */
	public static boolean sendOrCopyReport(Context context, String subject, String body) {
		final String email = BrandConfig.crashReportEmail();
		final Intent emailIntent = new Intent(Intent.ACTION_SEND);
		if (email != null && !email.isEmpty()) {
			emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[] { email });
		}
		emailIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
		emailIntent.putExtra(Intent.EXTRA_TEXT, body);
		emailIntent.setType("message/rfc822");
		if (!(context instanceof Activity)) {
			emailIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		}

		try {
			context.startActivity(emailIntent);
			return true;
		} catch (ActivityNotFoundException ignored) {
			// Fall back to generic text/plain share chooser below
		}

		final Intent shareIntent = new Intent(Intent.ACTION_SEND);
		if (email != null && !email.isEmpty()) {
			shareIntent.putExtra(Intent.EXTRA_EMAIL, new String[] { email });
		}
		shareIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
		shareIntent.putExtra(Intent.EXTRA_TEXT, body);
		shareIntent.setType("text/plain");

		final Intent chooser = Intent.createChooser(shareIntent, subject);
		if (!(context instanceof Activity)) {
			chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		}
		try {
			context.startActivity(chooser);
			return true;
		} catch (ActivityNotFoundException ignored) {
			// Fall back to clipboard below
		}

		final ClipboardManager clipboard =
			(ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
		if (clipboard != null) {
			clipboard.setPrimaryClip(ClipData.newPlainText(subject, body));
		}
		Toast.makeText(context, "Diagnostic report copied to clipboard.", Toast.LENGTH_LONG).show();
		return false;
	}
}
