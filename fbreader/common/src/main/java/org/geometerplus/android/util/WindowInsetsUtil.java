/*
 * Copyright (C) 2026 FBReader-Android-2 Contributors
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */

package org.geometerplus.android.util;

import android.graphics.Insets;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * Native Android 16+ (SDK 36+) Edge-to-Edge, WindowInsetsController, and DisplayCutout helpers
 * (ADR-0005, T08).
 */
public final class WindowInsetsUtil {
	private WindowInsetsUtil() {
	}

	/**
	 * Configures edge-to-edge rendering and transient immersive system bars using platform
	 * {@link WindowInsetsController} instead of deprecated setSystemUiVisibility/FLAG_FULLSCREEN.
	 */
	public static void configureSystemBars(Window window, boolean hideSystemBars) {
		configureSystemBars(window, hideSystemBars, true);
	}

	@SuppressWarnings("deprecation")
	public static void configureSystemBars(Window window, boolean hideSystemBars, boolean immersiveSticky) {
		if (window == null) {
			return;
		}
		window.setDecorFitsSystemWindows(false);
		final WindowManager.LayoutParams attrs = window.getAttributes();
		if (attrs != null && attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
			attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
			window.setAttributes(attrs);
		}
		// Ensure DecorView is initialized before obtaining WindowInsetsController
		window.getDecorView();
		final WindowInsetsController controller = window.getInsetsController();
		if (controller == null) {
			return;
		}
		controller.setSystemBarsBehavior(
			immersiveSticky
				? WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
				: WindowInsetsController.BEHAVIOR_DEFAULT
		);
		if (hideSystemBars) {
			controller.hide(WindowInsets.Type.systemBars());
		} else {
			controller.show(WindowInsets.Type.systemBars());
		}
	}

	/**
	 * Computes safe reader canvas insets:
	 * - Immersive reading (hideSystemBars == true): protects against display cutouts even when bars are hidden.
	 * - Visible system bars (hideSystemBars == false): union of display cutouts and visible system bars.
	 */
	public static Insets computeReaderSafeInsets(WindowInsets insets, boolean hideSystemBars) {
		if (insets == null) {
			return Insets.NONE;
		}
		final Insets cutout = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
		if (hideSystemBars) {
			return cutout;
		}
		final Insets systemBars = insets.getInsets(WindowInsets.Type.systemBars());
		return Insets.max(cutout, systemBars);
	}

	/**
	 * Computes bottom/horizontal overlay insets so reader popups and toasts clear gesture handles,
	 * 3-button navigation bars, display cutouts, and active IME.
	 */
	public static Insets computeOverlayInsets(WindowInsets insets) {
		if (insets == null) {
			return Insets.NONE;
		}
		final Insets navAndCutout = insets.getInsetsIgnoringVisibility(
			WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout()
		);
		final Insets ime = insets.getInsets(WindowInsets.Type.ime());
		return Insets.max(navAndCutout, ime);
	}

	/**
	 * Applies top+horizontal system-bar/cutout padding to {@code topView} and bottom+horizontal
	 * padding to {@code bottomView}. If {@code topView == bottomView}, applies all four sides
	 * idempotently to that view.
	 */
	public static void applySystemBarPadding(
		final View rootView,
		final View topView,
		final View bottomView
	) {
		applySystemBarPadding(rootView, topView, bottomView, false);
	}

	public static void applySystemBarPadding(
		final View rootView,
		final View topView,
		final View bottomView,
		final boolean includeIme
	) {
		if (rootView == null) {
			return;
		}
		final int topInitL = topView != null ? topView.getPaddingLeft() : 0;
		final int topInitT = topView != null ? topView.getPaddingTop() : 0;
		final int topInitR = topView != null ? topView.getPaddingRight() : 0;
		final int topInitB = topView != null ? topView.getPaddingBottom() : 0;

		final int botInitL = bottomView != null ? bottomView.getPaddingLeft() : 0;
		final int botInitT = bottomView != null ? bottomView.getPaddingTop() : 0;
		final int botInitR = bottomView != null ? bottomView.getPaddingRight() : 0;
		final int botInitB = bottomView != null ? bottomView.getPaddingBottom() : 0;

		final int mask = WindowInsets.Type.systemBars()
			| WindowInsets.Type.displayCutout()
			| (includeIme ? WindowInsets.Type.ime() : 0);

		rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				final Insets safe = insets.getInsets(mask);
				if (topView != null && topView == bottomView) {
					topView.setPadding(
						topInitL + safe.left,
						topInitT + safe.top,
						topInitR + safe.right,
						topInitB + safe.bottom
					);
				} else {
					if (topView != null) {
						topView.setPadding(
							topInitL + safe.left,
							topInitT + safe.top,
							topInitR + safe.right,
							topInitB
						);
					}
					if (bottomView != null) {
						bottomView.setPadding(
							botInitL + safe.left,
							botInitT,
							botInitR + safe.right,
							botInitB + safe.bottom
						);
					}
				}
				return insets;
			}
		});
		requestApplyInsetsWhenAttached(rootView);
	}

	/**
	 * Applies safe padding to a ListView with clipToPadding=false so items scroll cleanly
	 * into the edge-to-edge area without getting trapped under system bars or cutouts.
	 */
	public static void applyListViewInsets(
		final ViewGroup listView,
		final boolean applyTop,
		final boolean includeIme
	) {
		if (listView == null) {
			return;
		}
		listView.setClipToPadding(false);
		final int initL = listView.getPaddingLeft();
		final int initT = listView.getPaddingTop();
		final int initR = listView.getPaddingRight();
		final int initB = listView.getPaddingBottom();

		final int mask = (applyTop ? WindowInsets.Type.systemBars() : WindowInsets.Type.navigationBars())
			| WindowInsets.Type.displayCutout()
			| (includeIme ? WindowInsets.Type.ime() : 0);

		listView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				final Insets safe = insets.getInsets(mask);
				v.setPadding(
					initL + safe.left,
					applyTop ? initT + safe.top : initT,
					initR + safe.right,
					initB + safe.bottom
				);
				return insets;
			}
		});
		requestApplyInsetsWhenAttached(listView);
	}

	/**
	 * Applies bottom and horizontal navigation-bar/cutout/IME padding idempotently to bottom-anchored
	 * overlays such as reader PopupPanels and NavigationWindow.
	 */
	public static void applyBottomOverlayPadding(final View view) {
		if (view == null) {
			return;
		}
		final int initL = view.getPaddingLeft();
		final int initT = view.getPaddingTop();
		final int initR = view.getPaddingRight();
		final int initB = view.getPaddingBottom();

		view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				final Insets overlay = computeOverlayInsets(insets);
				v.setPadding(
					initL + overlay.left,
					initT,
					initR + overlay.right,
					initB + overlay.bottom
				);
				return insets;
			}
		});
		requestApplyInsetsWhenAttached(view);
	}

	public static void requestApplyInsetsWhenAttached(final View view) {
		if (view == null) {
			return;
		}
		if (view.isAttachedToWindow()) {
			view.requestApplyInsets();
		} else {
			view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
				@Override
				public void onViewAttachedToWindow(View v) {
					v.removeOnAttachStateChangeListener(this);
					v.requestApplyInsets();
				}

				@Override
				public void onViewDetachedFromWindow(View v) {
				}
			});
		}
	}
}
