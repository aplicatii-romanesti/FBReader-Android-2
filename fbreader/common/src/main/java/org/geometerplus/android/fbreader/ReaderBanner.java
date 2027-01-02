/*
 * Copyright (C) 2026 FBReader-Android-2 Contributors
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 */

package org.geometerplus.android.fbreader;

import java.lang.ref.WeakReference;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.geometerplus.android.util.WindowInsetsUtil;

/**
 * Lightweight, lifecycle-safe in-Activity bottom banner replacing the retired toast overlay library
 * (T21 / F-3RD-03).
 */
public final class ReaderBanner {
	public static final int DURATION_SHORT = 2000;
	public static final int DURATION_LONG = 3500;
	public static final int DURATION_EXTRA_LONG = 4500;

	private final WeakReference<Activity> myActivityRef;
	private CharSequence myText = "";
	private CharSequence myButtonLabel;
	private View.OnClickListener myButtonClickListener;
	private Runnable myOnDismissListener;
	private int myDurationMs = DURATION_LONG;
	private float myTextSizeSp = 15f;
	private float myButtonTextSizeSp = 13f;
	private Typeface myTypeface;

	private final Handler myHandler = new Handler(Looper.getMainLooper());
	private View myBannerView;
	private boolean myShowing;

	private final Runnable myAutoDismissRunnable = new Runnable() {
		@Override
		public void run() {
			dismiss();
		}
	};

	public ReaderBanner(Activity activity) {
		myActivityRef = new WeakReference<>(activity);
	}

	public ReaderBanner setText(CharSequence text) {
		myText = text != null ? text : "";
		return this;
	}

	public ReaderBanner setDuration(int durationMs) {
		myDurationMs = durationMs > 0 ? durationMs : DURATION_LONG;
		return this;
	}

	public ReaderBanner setAction(CharSequence label, View.OnClickListener listener) {
		myButtonLabel = label;
		myButtonClickListener = listener;
		return this;
	}

	public ReaderBanner setOnDismissListener(Runnable onDismissListener) {
		myOnDismissListener = onDismissListener;
		return this;
	}

	public ReaderBanner setTextSize(float sp) {
		if (sp > 0f) {
			myTextSizeSp = sp;
		}
		return this;
	}

	public ReaderBanner setButtonTextSize(float sp) {
		if (sp > 0f) {
			myButtonTextSizeSp = sp;
		}
		return this;
	}

	public ReaderBanner setTypeface(Typeface typeface) {
		myTypeface = typeface;
		return this;
	}

	public boolean isShowing() {
		return myShowing && myBannerView != null && myBannerView.getParent() != null;
	}

	public void show() {
		final Activity activity = myActivityRef.get();
		if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
			return;
		}
		final ViewGroup contentRoot = (ViewGroup)activity.findViewById(android.R.id.content);
		if (contentRoot == null) {
			return;
		}
		dismiss();

		final float density = activity.getResources().getDisplayMetrics().density;
		final int marginH = Math.round(12 * density);
		final int marginB = Math.round(12 * density);
		final int padH = Math.round(16 * density);
		final int padV = Math.round(12 * density);

		final LinearLayout container = new LinearLayout(activity);
		container.setOrientation(LinearLayout.HORIZONTAL);
		container.setGravity(Gravity.CENTER_VERTICAL);
		container.setPadding(padH, padV, padH, padV);
		container.setElevation(8f * density);

		final GradientDrawable bg = new GradientDrawable();
		bg.setColor(0xEE222222);
		bg.setCornerRadius(10f * density);
		container.setBackground(bg);

		final TextView textView = new TextView(activity);
		textView.setText(myText);
		textView.setTextColor(Color.WHITE);
		textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, myTextSizeSp);
		textView.setMaxLines(6);
		textView.setEllipsize(TextUtils.TruncateAt.END);
		if (myTypeface != null) {
			textView.setTypeface(myTypeface);
		}
		final LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
			0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
		);
		container.addView(textView, textLp);

		if (myButtonLabel != null && myButtonLabel.length() > 0 && myButtonClickListener != null) {
			final Button actionBtn = new Button(activity, null, android.R.attr.borderlessButtonStyle);
			actionBtn.setText(myButtonLabel);
			actionBtn.setTextColor(0xFF90CAF9);
			actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, myButtonTextSizeSp);
			actionBtn.setAllCaps(true);
			if (myTypeface != null) {
				actionBtn.setTypeface(myTypeface, Typeface.BOLD);
			}
			actionBtn.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final View.OnClickListener listener = myButtonClickListener;
					dismiss();
					if (listener != null) {
						listener.onClick(v);
					}
				}
			});
			final LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
			);
			btnLp.setMarginStart(Math.round(8 * density));
			container.addView(actionBtn, btnLp);
		}

		final FrameLayout.LayoutParams rootLp = new FrameLayout.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.WRAP_CONTENT,
			Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
		);
		rootLp.setMargins(marginH, 0, marginH, marginB);

		container.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				final Insets overlay = WindowInsetsUtil.computeOverlayInsets(insets);
				final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)v.getLayoutParams();
				if (lp != null) {
					lp.leftMargin = marginH + overlay.left;
					lp.rightMargin = marginH + overlay.right;
					lp.bottomMargin = marginB + overlay.bottom;
					v.setLayoutParams(lp);
				}
				return insets;
			}
		});

		contentRoot.addView(container, rootLp);
		WindowInsetsUtil.requestApplyInsetsWhenAttached(container);

		myBannerView = container;
		myShowing = true;
		myHandler.removeCallbacks(myAutoDismissRunnable);
		myHandler.postDelayed(myAutoDismissRunnable, myDurationMs);
	}

	public void dismiss() {
		myHandler.removeCallbacks(myAutoDismissRunnable);
		final boolean wasShowing = myShowing;
		myShowing = false;
		if (myBannerView != null) {
			if (myBannerView.getParent() instanceof ViewGroup) {
				((ViewGroup)myBannerView.getParent()).removeView(myBannerView);
			}
			myBannerView = null;
		}
		if (wasShowing && myOnDismissListener != null) {
			myOnDismissListener.run();
		}
	}
}
