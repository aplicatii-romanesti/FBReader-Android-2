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

package org.geometerplus.android.util;

import java.lang.ref.WeakReference;
import java.util.LinkedList;
import java.util.Queue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.geometerplus.zlibrary.core.application.ZLApplication;
import org.geometerplus.zlibrary.core.resources.ZLResource;

/**
 * Lifecycle-safe in-window progress indicator helpers using {@link WeakReference}-guarded
 * {@link AlertDialog} with an indeterminate {@link ProgressBar} (T21).
 */
public abstract class UIUtil {
	private static final Object ourMonitor = new Object();
	private static WeakReference<AlertDialog> ourProgressRef = new WeakReference<>(null);
	private static WeakReference<TextView> ourProgressMessageRef = new WeakReference<>(null);

	private static final class TaskItem {
		final Runnable Action;
		final String Message;

		TaskItem(Runnable action, String message) {
			Action = action;
			Message = message;
		}
	}

	private static final Queue<TaskItem> ourTaskQueue = new LinkedList<>();
	private static final Handler ourMainHandler = new Handler(Looper.getMainLooper());

	private static AlertDialog showProgressIndicator(Context context, String message, TextView[] messageHolder) {
		if (!(context instanceof Activity)) {
			return null;
		}
		final Activity activity = (Activity)context;
		if (activity.isFinishing() || activity.isDestroyed()) {
			return null;
		}
		final float density = activity.getResources().getDisplayMetrics().density;
		final int pad = Math.round(20 * density);

		final LinearLayout container = new LinearLayout(activity);
		container.setOrientation(LinearLayout.HORIZONTAL);
		container.setGravity(Gravity.CENTER_VERTICAL);
		container.setPadding(pad, pad, pad, pad);

		final ProgressBar spinner = new ProgressBar(activity, null, android.R.attr.progressBarStyle);
		spinner.setIndeterminate(true);
		container.addView(spinner);

		final TextView textView = new TextView(activity);
		textView.setText(message);
		textView.setPadding(Math.round(16 * density), 0, 0, 0);
		container.addView(textView);
		if (messageHolder != null && messageHolder.length > 0) {
			messageHolder[0] = textView;
		}

		final AlertDialog dialog = new AlertDialog.Builder(activity)
			.setView(container)
			.setCancelable(false)
			.create();
		dialog.show();
		return dialog;
	}

	private static void dismissSafely(AlertDialog dialog) {
		if (dialog == null) {
			return;
		}
		try {
			if (dialog.isShowing()) {
				dialog.dismiss();
			}
		} catch (Exception ignored) {
		}
	}

	public static void wait(String key, String param, Runnable action, Context context) {
		waitInternal(getWaitMessage(key).replace("%s", param), action, context);
	}

	public static void wait(String key, Runnable action, Context context) {
		waitInternal(getWaitMessage(key), action, context);
	}

	private static String getWaitMessage(String key) {
		return ZLResource.resource("dialog").getResource("waitMessage").getResource(key).getValue();
	}

	private static void waitInternal(final String message, final Runnable action, final Context context) {
		final boolean shouldStartWorker;
		synchronized (ourMonitor) {
			ourTaskQueue.offer(new TaskItem(action, message));
			final AlertDialog existing = ourProgressRef.get();
			if (existing == null || !existing.isShowing()) {
				final TextView[] msgOut = new TextView[1];
				final AlertDialog created = showProgressIndicator(context, message, msgOut);
				ourProgressRef = new WeakReference<>(created);
				ourProgressMessageRef = new WeakReference<>(msgOut[0]);
				shouldStartWorker = true;
			} else {
				shouldStartWorker = false;
			}
		}
		if (!shouldStartWorker) {
			return;
		}
		final WeakReference<Context> contextRef = new WeakReference<>(context);
		new Thread(new Runnable() {
			@Override
			public void run() {
				while (true) {
					final TaskItem item;
					synchronized (ourMonitor) {
						item = ourTaskQueue.poll();
						if (item == null) {
							break;
						}
					}
					try {
						item.Action.run();
					} finally {
						ourMainHandler.post(new Runnable() {
							@Override
							public void run() {
								synchronized (ourMonitor) {
									final TaskItem next = ourTaskQueue.peek();
									if (next == null) {
										dismissSafely(ourProgressRef.get());
										ourProgressRef = new WeakReference<>(null);
										ourProgressMessageRef = new WeakReference<>(null);
									} else {
										final TextView tv = ourProgressMessageRef.get();
										if (tv != null) {
											tv.setText(next.Message);
										}
									}
									ourMonitor.notifyAll();
								}
							}
						});
					}
					if (contextRef.get() == null) {
						break;
					}
				}
			}
		}, "FBReader-UIUtil-Wait").start();
	}

	public static ZLApplication.SynchronousExecutor createExecutor(final Activity activity, final String key) {
		final WeakReference<Activity> activityRef = new WeakReference<>(activity);
		return new ZLApplication.SynchronousExecutor() {
			private final ZLResource myResource =
				ZLResource.resource("dialog").getResource("waitMessage");
			private final String myMessage = myResource.getResource(key).getValue();
			private volatile WeakReference<AlertDialog> myProgressRef = new WeakReference<>(null);
			private volatile WeakReference<TextView> myMessageRef = new WeakReference<>(null);

			@Override
			public void execute(final Runnable action, final Runnable uiPostAction) {
				final Activity act = activityRef.get();
				if (act == null || act.isFinishing() || act.isDestroyed()) {
					return;
				}
				act.runOnUiThread(new Runnable() {
					@Override
					public void run() {
						final Activity liveAct = activityRef.get();
						if (liveAct == null || liveAct.isFinishing() || liveAct.isDestroyed()) {
							return;
						}
						final TextView[] msgOut = new TextView[1];
						final AlertDialog dialog = showProgressIndicator(liveAct, myMessage, msgOut);
						myProgressRef = new WeakReference<>(dialog);
						myMessageRef = new WeakReference<>(msgOut[0]);

						final Thread runner = new Thread(new Runnable() {
							@Override
							public void run() {
								try {
									action.run();
								} finally {
									ourMainHandler.post(new Runnable() {
										@Override
										public void run() {
											dismissSafely(myProgressRef.get());
											myProgressRef = new WeakReference<>(null);
											myMessageRef = new WeakReference<>(null);
											final Activity postAct = activityRef.get();
											if (uiPostAction != null && postAct != null
													&& !postAct.isFinishing() && !postAct.isDestroyed()) {
												uiPostAction.run();
											}
										}
									});
								}
							}
						}, "FBReader-UIUtil-Executor");
						runner.setPriority(Thread.MAX_PRIORITY);
						runner.start();
					}
				});
			}

			private void updateMessage(final String message) {
				ourMainHandler.post(new Runnable() {
					@Override
					public void run() {
						final TextView tv = myMessageRef.get();
						if (tv != null) {
							tv.setText(message);
						}
					}
				});
			}

			@Override
			public void executeAux(String auxKey, Runnable runnable) {
				updateMessage(myResource.getResource(auxKey).getValue());
				try {
					runnable.run();
				} finally {
					updateMessage(myMessage);
				}
			}
		};
	}
}
