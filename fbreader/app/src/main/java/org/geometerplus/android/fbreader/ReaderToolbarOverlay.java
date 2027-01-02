/*
 * Copyright (C) 2026 FBReader-Android-2 Contributors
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

package org.geometerplus.android.fbreader;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Insets;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.fbreader.util.Boolean3;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.fbreader.BrandConfig;
import org.geometerplus.fbreader.fbreader.ActionCode;
import org.geometerplus.fbreader.fbreader.FBReaderApp;

import org.geometerplus.android.fbreader.api.MenuNode;
import org.geometerplus.android.fbreader.api.PluginApi;
import org.geometerplus.android.util.WindowInsetsUtil;

/**
 * Modern translucent in-window reader overlay toolbar replacing Gingerbread's
 * {@link android.app.Activity#openOptionsMenu()} panel (ADR-0005, T19).
 *
 * <p>Respects {@link WindowInsets} (T08), {@link BrandConfig} menu toggles (T14),
 * {@code sw >= 600dp} orientation-lock suppression (T19), and integrates with
 * {@link FBReader}'s Predictive Back stack (T07).
 */
final class ReaderToolbarOverlay {
	private final FBReader myActivity;
	private final FBReaderApp myApp;
	private final View myOverlayRoot;
	private final View myTopBar;
	private final View myBottomBar;
	private final TextView myTitleView;
	private final ImageButton myLocalSearchButton;
	private final ImageButton mySearchButton;
	private final Button myMoreButton;
	private final LinearLayout myBottomActionsContainer;

	private final int myTopInitL, myTopInitT, myTopInitR, myTopInitB;
	private final int myBotInitL, myBotInitT, myBotInitR, myBotInitB;

	private AlertDialog myMoreDialog;

	ReaderToolbarOverlay(FBReader activity, FBReaderApp app, View rootView) {
		myActivity = activity;
		myApp = app;
		myOverlayRoot = rootView.findViewById(R.id.reader_toolbar_overlay);
		myTopBar = rootView.findViewById(R.id.reader_overlay_top_bar);
		myBottomBar = rootView.findViewById(R.id.reader_overlay_bottom_bar);
		myTitleView = rootView.findViewById(R.id.reader_overlay_title);
		myLocalSearchButton = rootView.findViewById(R.id.reader_overlay_local_search);
		mySearchButton = rootView.findViewById(R.id.reader_overlay_search);
		myMoreButton = rootView.findViewById(R.id.reader_overlay_more);
		myBottomActionsContainer = rootView.findViewById(R.id.reader_overlay_bottom_actions);

		myTopInitL = myTopBar.getPaddingLeft();
		myTopInitT = myTopBar.getPaddingTop();
		myTopInitR = myTopBar.getPaddingRight();
		myTopInitB = myTopBar.getPaddingBottom();

		myBotInitL = myBottomBar.getPaddingLeft();
		myBotInitT = myBottomBar.getPaddingTop();
		myBotInitR = myBottomBar.getPaddingRight();
		myBotInitB = myBottomBar.getPaddingBottom();

		final View scrim = rootView.findViewById(R.id.reader_overlay_scrim);
		scrim.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				hide();
			}
		});

		myLocalSearchButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				runAction(ActionCode.SEARCH_LOCAL_LIBRARY);
			}
		});

		mySearchButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				runAction(ActionCode.SEARCH);
			}
		});

		myMoreButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				showMoreMenuDialog();
			}
		});

		myOverlayRoot.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
			@Override
			public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
				final Insets topInsets = insets.getInsetsIgnoringVisibility(
					WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()
				);
				myTopBar.setPadding(
					myTopInitL + topInsets.left,
					myTopInitT + topInsets.top,
					myTopInitR + topInsets.right,
					myTopInitB
				);
				final Insets bottomInsets = WindowInsetsUtil.computeOverlayInsets(insets);
				myBottomBar.setPadding(
					myBotInitL + bottomInsets.left,
					myBotInitT,
					myBotInitR + bottomInsets.right,
					myBotInitB + bottomInsets.bottom
				);
				return insets;
			}
		});
	}

	boolean isVisible() {
		return myOverlayRoot != null && myOverlayRoot.getVisibility() == View.VISIBLE;
	}

	void toggle() {
		if (isVisible()) {
			hide();
		} else {
			show();
		}
	}

	void show() {
		if (myOverlayRoot == null) {
			return;
		}
		refreshContent();
		myOverlayRoot.setVisibility(View.VISIBLE);
		myOverlayRoot.bringToFront();
		WindowInsetsUtil.requestApplyInsetsWhenAttached(myOverlayRoot);
		myActivity.onReaderToolbarVisibilityChanged(true);
	}

	void hide() {
		dismissMoreDialog();
		if (myOverlayRoot != null && myOverlayRoot.getVisibility() != View.GONE) {
			myOverlayRoot.setVisibility(View.GONE);
			myActivity.onReaderToolbarVisibilityChanged(false);
		}
	}

	void refreshIfVisible() {
		if (isVisible()) {
			refreshContent();
		}
	}

	private void dismissMoreDialog() {
		if (myMoreDialog != null && myMoreDialog.isShowing()) {
			myMoreDialog.dismiss();
		}
		myMoreDialog = null;
	}

	private void runAction(String actionId) {
		hide();
		if (actionId != null) {
			myApp.runAction(actionId);
		}
	}

	private static String menuLabel(String key) {
		final ZLResource res = ZLResource.resource("menu").getResource(key);
		if (res.hasValue()) {
			final String value = res.getValue();
			if (value != null && !value.trim().isEmpty()) {
				return value.trim();
			}
		}
		return key;
	}

	private boolean isActionAvailable(String actionId) {
		return myApp.isActionVisible(actionId) && myApp.isActionEnabled(actionId);
	}

	private void refreshContent() {
		final CharSequence title = myActivity.getTitle();
		myTitleView.setText(title != null && title.length() > 0 ? title : myActivity.getString(R.string.app_name));

		final boolean showLocalSearch = isActionAvailable(ActionCode.SEARCH_LOCAL_LIBRARY);
		myLocalSearchButton.setVisibility(showLocalSearch ? View.VISIBLE : View.GONE);
		myLocalSearchButton.setContentDescription(menuLabel(ActionCode.SEARCH_LOCAL_LIBRARY));

		final boolean showSearch = isActionAvailable(ActionCode.SEARCH);
		mySearchButton.setVisibility(showSearch ? View.VISIBLE : View.GONE);
		mySearchButton.setContentDescription(menuLabel(ActionCode.SEARCH));

		myMoreButton.setContentDescription(
			ZLResource.resource("toast").getResource("more").getValue()
		);

		myBottomActionsContainer.removeAllViews();
		addPrimaryActionButton(ActionCode.SHOW_LIBRARY, org.fbreader.common.R.drawable.ic_menu_library);
		if (BrandConfig.enableExternalFileIntents()) {
			addPrimaryActionButton(ActionCode.IMPORT_BOOK, org.fbreader.common.R.drawable.ic_menu_add);
		}
		addPrimaryActionButton(ActionCode.SHOW_TOC, org.fbreader.common.R.drawable.ic_menu_toc);
		addPrimaryActionButton(ActionCode.SHOW_BOOKMARKS, org.fbreader.common.R.drawable.ic_menu_bookmarks);
		if (isActionAvailable(ActionCode.SWITCH_TO_NIGHT_PROFILE)) {
			addPrimaryActionButton(ActionCode.SWITCH_TO_NIGHT_PROFILE, org.fbreader.common.R.drawable.ic_menu_night);
		} else if (isActionAvailable(ActionCode.SWITCH_TO_DAY_PROFILE)) {
			addPrimaryActionButton(ActionCode.SWITCH_TO_DAY_PROFILE, org.fbreader.common.R.drawable.ic_menu_day);
		}
		addPrimaryActionButton(ActionCode.SHOW_PREFERENCES, android.R.drawable.ic_menu_preferences);
	}

	private void addPrimaryActionButton(final String actionId, int iconRes) {
		if (!isActionAvailable(actionId)) {
			return;
		}
		final int dp = (int)TypedValue.applyDimension(
			TypedValue.COMPLEX_UNIT_DIP, 1, myActivity.getResources().getDisplayMetrics()
		);
		final int padH = Math.max(8, 10 * dp);
		final int padV = Math.max(6, 6 * dp);
		final int iconSize = Math.max(24, 24 * dp);

		final LinearLayout item = new LinearLayout(myActivity);
		item.setOrientation(LinearLayout.VERTICAL);
		item.setGravity(Gravity.CENTER);
		item.setPadding(padH, padV, padH, padV);
		item.setMinimumWidth(Math.max(64, 68 * dp));
		item.setClickable(true);
		item.setFocusable(true);
		item.setTag(actionId);

		final TypedValue selectableBg = new TypedValue();
		if (myActivity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectableBg, true)) {
			item.setBackgroundResource(selectableBg.resourceId);
		}

		final ImageView icon = new ImageView(myActivity);
		final LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
		icon.setLayoutParams(iconLp);
		icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
		icon.setImageResource(iconRes);
		item.addView(icon);

		final TextView label = new TextView(myActivity);
		final String text = menuLabel(actionId);
		label.setText(text);
		label.setTextColor(Color.WHITE);
		label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
		label.setMaxLines(1);
		label.setEllipsize(TextUtils.TruncateAt.END);
		label.setGravity(Gravity.CENTER);
		final LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
			LinearLayout.LayoutParams.WRAP_CONTENT,
			LinearLayout.LayoutParams.WRAP_CONTENT
		);
		labelLp.topMargin = Math.max(2, 3 * dp);
		label.setLayoutParams(labelLp);
		item.addView(label);

		item.setContentDescription(text);
		item.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View v) {
				runAction(actionId);
			}
		});

		final LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
			0,
			LinearLayout.LayoutParams.WRAP_CONTENT,
			1.0f
		);
		myBottomActionsContainer.addView(item, itemLp);
	}

	private void showMoreMenuDialog() {
		dismissMoreDialog();

		final Set<String> primaryCodes = new LinkedHashSet<String>();
		primaryCodes.add(ActionCode.SHOW_LIBRARY);
		primaryCodes.add(ActionCode.IMPORT_BOOK);
		primaryCodes.add(ActionCode.SHOW_TOC);
		primaryCodes.add(ActionCode.SHOW_BOOKMARKS);
		primaryCodes.add(ActionCode.SWITCH_TO_NIGHT_PROFILE);
		primaryCodes.add(ActionCode.SWITCH_TO_DAY_PROFILE);
		primaryCodes.add(ActionCode.SEARCH);
		primaryCodes.add(ActionCode.SEARCH_LOCAL_LIBRARY);
		primaryCodes.add(ActionCode.SHOW_PREFERENCES);

		final List<MenuNode> nodes = MenuData.topLevelNodes(myActivity.getResources().getConfiguration());
		final List<String> labels = new ArrayList<String>();
		final List<MenuNode> visibleNodes = new ArrayList<MenuNode>();
		final List<String> pluginActionIds = new ArrayList<String>();

		for (MenuNode node : nodes) {
			if (node instanceof MenuNode.Item) {
				if (primaryCodes.contains(node.Code)) {
					continue;
				}
				if (isActionAvailable(node.Code)) {
					labels.add(formatNodeLabel(node.Code));
					visibleNodes.add(node);
				}
			} else if (node instanceof MenuNode.Submenu) {
				final MenuNode.Submenu submenu = (MenuNode.Submenu)node;
				if (hasVisibleChild(submenu)) {
					labels.add(menuLabel(submenu.Code) + " \u2026");
					visibleNodes.add(submenu);
				}
			}
		}

		final List<PluginApi.MenuActionInfo> pluginMenus = myActivity.getPluginMenuActions();
		for (int i = 0; i < pluginMenus.size(); i++) {
			final String actionId = FBReader.PLUGIN_ACTION_PREFIX + i;
			if (isActionAvailable(actionId)) {
				labels.add(pluginMenus.get(i).MenuItemName);
				visibleNodes.add(null);
				pluginActionIds.add(actionId);
			}
		}

		if (labels.isEmpty()) {
			return;
		}

		final int pluginStartIndex = visibleNodes.size() - pluginActionIds.size();
		myMoreDialog = new AlertDialog.Builder(myActivity)
			.setItems(labels.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int which) {
					final MenuNode selected = visibleNodes.get(which);
					if (selected instanceof MenuNode.Item) {
						runAction(selected.Code);
					} else if (selected instanceof MenuNode.Submenu) {
						showSubmenuDialog((MenuNode.Submenu)selected);
					} else {
						final int pluginIdx = which - pluginStartIndex;
						if (pluginIdx >= 0 && pluginIdx < pluginActionIds.size()) {
							runAction(pluginActionIds.get(pluginIdx));
						}
					}
				}
			})
			.create();
		myMoreDialog.show();
	}

	private void showSubmenuDialog(final MenuNode.Submenu submenu) {
		dismissMoreDialog();
		final List<String> labels = new ArrayList<String>();
		final List<String> actionIds = new ArrayList<String>();
		for (MenuNode child : submenu.Children) {
			if (child instanceof MenuNode.Item && isActionAvailable(child.Code)) {
				labels.add(formatNodeLabel(child.Code));
				actionIds.add(child.Code);
			}
		}
		if (labels.isEmpty()) {
			return;
		}
		myMoreDialog = new AlertDialog.Builder(myActivity)
			.setTitle(menuLabel(submenu.Code))
			.setItems(labels.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int which) {
					runAction(actionIds.get(which));
				}
			})
			.create();
		myMoreDialog.show();
	}

	private boolean hasVisibleChild(MenuNode.Submenu submenu) {
		for (MenuNode child : submenu.Children) {
			if (child instanceof MenuNode.Item && isActionAvailable(child.Code)) {
				return true;
			}
		}
		return false;
	}

	private String formatNodeLabel(String actionId) {
		final String base = menuLabel(actionId);
		if (myApp.isActionChecked(actionId) == Boolean3.TRUE) {
			return "\u2713 " + base;
		}
		return base;
	}
}
