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

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.util.Log;

/**
 * Zero-permission local crash report persistence (capped at 64 KB) and Android {@link ApplicationExitInfo}
 * historical process-exit diagnostics (T26 / F-OBS-03, F-OBS-05).
 */
public final class CrashReportHistory {
	private static final String TAG = "CrashReportHistory";
	public static final String LAST_CRASH_FILE_NAME = "last_crash_report.txt";
	public static final int MAX_REPORT_BYTES = 64 * 1024;
	private static final byte[] TRUNCATION_NOTICE = "\n... [truncated to 64 KB]\n".getBytes(StandardCharsets.UTF_8);

	private CrashReportHistory() {
	}

	public static File getLastCrashFile(Context context) {
		final File filesDir = context.getFilesDir();
		return filesDir != null ? new File(filesDir, LAST_CRASH_FILE_NAME) : null;
	}

	public static boolean saveLastCrashReport(Context context, String reportText) {
		if (context == null || reportText == null) {
			return false;
		}
		final File target = getLastCrashFile(context);
		if (target == null) {
			return false;
		}
		final byte[] raw = reportText.getBytes(StandardCharsets.UTF_8);
		final byte[] bounded = truncateToMaxBytes(raw, MAX_REPORT_BYTES);
		try (FileOutputStream fos = new FileOutputStream(target, false)) {
			fos.write(bounded);
			fos.flush();
			return true;
		} catch (Throwable t) {
			Log.w(TAG, "Failed to persist last crash report", t);
			return false;
		}
	}

	static byte[] truncateToMaxBytes(byte[] raw, int maxBytes) {
		if (raw.length <= maxBytes) {
			return raw;
		}
		if (maxBytes <= TRUNCATION_NOTICE.length) {
			final byte[] tiny = new byte[Math.max(0, maxBytes)];
			System.arraycopy(raw, 0, tiny, 0, tiny.length);
			return tiny;
		}
		int prefixLen = maxBytes - TRUNCATION_NOTICE.length;
		// Avoid splitting a multi-byte UTF-8 sequence in the middle
		while (prefixLen > 0 && (raw[prefixLen] & 0xC0) == 0x80) {
			prefixLen--;
		}
		final byte[] out = new byte[prefixLen + TRUNCATION_NOTICE.length];
		System.arraycopy(raw, 0, out, 0, prefixLen);
		System.arraycopy(TRUNCATION_NOTICE, 0, out, prefixLen, TRUNCATION_NOTICE.length);
		return out;
	}

	public static String readLastCrashReport(Context context) {
		if (context == null) {
			return null;
		}
		final File target = getLastCrashFile(context);
		if (target == null || !target.isFile()) {
			return null;
		}
		final long len = target.length();
		final int toRead = (int)Math.min(len, MAX_REPORT_BYTES);
		final byte[] buf = new byte[toRead];
		int offset = 0;
		try (FileInputStream fis = new FileInputStream(target)) {
			while (offset < toRead) {
				final int n = fis.read(buf, offset, toRead - offset);
				if (n < 0) {
					break;
				}
				offset += n;
			}
			return new String(buf, 0, offset, StandardCharsets.UTF_8);
		} catch (IOException e) {
			Log.w(TAG, "Failed to read last crash report", e);
			return null;
		}
	}

	public static List<String> getRecentExitSummaries(Context context, int maxNum) {
		if (context == null || maxNum <= 0) {
			return Collections.emptyList();
		}
		final ActivityManager am = (ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
		if (am == null) {
			return Collections.emptyList();
		}
		final List<ApplicationExitInfo> reasons;
		try {
			reasons = am.getHistoricalProcessExitReasons(context.getPackageName(), 0, maxNum);
		} catch (Throwable t) {
			Log.w(TAG, "Failed to query ApplicationExitInfo", t);
			return Collections.emptyList();
		}
		if (reasons == null || reasons.isEmpty()) {
			return Collections.emptyList();
		}
		final List<String> summaries = new ArrayList<String>(reasons.size());
		for (ApplicationExitInfo info : reasons) {
			final StringBuilder line = new StringBuilder();
			line.append(Instant.ofEpochMilli(info.getTimestamp()).toString())
				.append(" | process=").append(info.getProcessName())
				.append(" | pid=").append(info.getPid())
				.append(" | reason=").append(reasonToString(info.getReason()))
				.append(" | status=").append(info.getStatus())
				.append(" | importance=").append(info.getImportance());
			final String desc = info.getDescription();
			if (desc != null && !desc.isEmpty()) {
				line.append(" | desc=").append(desc);
			}
			summaries.add(line.toString());
		}
		return summaries;
	}

	public static String buildDiagnosticSummary(Context context, int maxExitReasons) {
		final StringBuilder sb = new StringBuilder();
		final List<String> exits = getRecentExitSummaries(context, maxExitReasons);
		if (!exits.isEmpty()) {
			sb.append("=== Recent Process Exits (ApplicationExitInfo) ===\n");
			for (String exit : exits) {
				sb.append("- ").append(exit).append('\n');
			}
			sb.append('\n');
		}
		final String lastCrash = readLastCrashReport(context);
		if (lastCrash != null && !lastCrash.isEmpty()) {
			sb.append("=== Last Uncaught Java Crash Report ===\n");
			sb.append(lastCrash);
		}
		return sb.toString();
	}

	static String reasonToString(int reason) {
		switch (reason) {
			case ApplicationExitInfo.REASON_EXIT_SELF:
				return "EXIT_SELF";
			case ApplicationExitInfo.REASON_SIGNALED:
				return "SIGNALED";
			case ApplicationExitInfo.REASON_LOW_MEMORY:
				return "LOW_MEMORY";
			case ApplicationExitInfo.REASON_CRASH:
				return "CRASH";
			case ApplicationExitInfo.REASON_CRASH_NATIVE:
				return "CRASH_NATIVE";
			case ApplicationExitInfo.REASON_ANR:
				return "ANR";
			case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
				return "INITIALIZATION_FAILURE";
			case ApplicationExitInfo.REASON_PERMISSION_CHANGE:
				return "PERMISSION_CHANGE";
			case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
				return "EXCESSIVE_RESOURCE_USAGE";
			case ApplicationExitInfo.REASON_USER_REQUESTED:
				return "USER_REQUESTED";
			case ApplicationExitInfo.REASON_USER_STOPPED:
				return "USER_STOPPED";
			case ApplicationExitInfo.REASON_DEPENDENCY_DIED:
				return "DEPENDENCY_DIED";
			case ApplicationExitInfo.REASON_OTHER:
				return "OTHER";
			case ApplicationExitInfo.REASON_FREEZER:
				return "FREEZER";
			case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE:
				return "PACKAGE_STATE_CHANGE";
			case ApplicationExitInfo.REASON_PACKAGE_UPDATED:
				return "PACKAGE_UPDATED";
			default:
				return "UNKNOWN(" + reason + ")";
		}
	}
}
