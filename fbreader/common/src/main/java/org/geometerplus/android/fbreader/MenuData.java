/*
 * Copyright (C) 2009-2017 FBReader.ORG Limited <contact@fbreader.org>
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

import java.util.*;

import android.content.res.Configuration;

import org.geometerplus.zlibrary.core.library.ZLibrary;
import org.geometerplus.zlibrary.ui.android.library.ZLAndroidLibrary;
import org.fbreader.common.R;

import org.geometerplus.fbreader.BrandConfig;
import org.geometerplus.fbreader.fbreader.ActionCode;

import org.geometerplus.android.fbreader.api.MenuNode;

public abstract class MenuData {
	private static List<MenuNode> ourNodes;
	private static int ourNodesVersion = -1;
	private static boolean ourAllowOrientationLock = true;

	private static void addToplevelNode(MenuNode node) {
		ourNodes.add(node);
	}

	public static synchronized List<MenuNode> topLevelNodes() {
		final ZLibrary zlibrary = ZLibrary.Instance();
		final boolean allowOrientationLock = !(zlibrary instanceof ZLAndroidLibrary)
			|| ((ZLAndroidLibrary)zlibrary).isOrientationLockAllowed();
		return topLevelNodes(allowOrientationLock);
	}

	public static synchronized List<MenuNode> topLevelNodes(Configuration config) {
		return topLevelNodes(ZLAndroidLibrary.isOrientationLockAllowed(config));
	}

	private static synchronized List<MenuNode> topLevelNodes(boolean allowOrientationLock) {
		final int currentVersion = BrandConfig.version();
		if (ourNodes == null || ourNodesVersion != currentVersion || ourAllowOrientationLock != allowOrientationLock) {
			ourNodesVersion = currentVersion;
			ourAllowOrientationLock = allowOrientationLock;
			final boolean clutterFree = BrandConfig.enableClutterFreeMenu();
			ourNodes = new ArrayList<MenuNode>();
			addToplevelNode(new MenuNode.Item(ActionCode.SHOW_LIBRARY, R.drawable.ic_menu_library));
			if (BrandConfig.enableExternalFileIntents()) {
				addToplevelNode(new MenuNode.Item(ActionCode.IMPORT_BOOK, R.drawable.ic_menu_add));
			}
			if (BrandConfig.enableNetworkLibrary()) {
				addToplevelNode(new MenuNode.Item(ActionCode.SHOW_NETWORK_LIBRARY, R.drawable.ic_menu_networklibrary));
			}
			addToplevelNode(new MenuNode.Item(ActionCode.SHOW_TOC, R.drawable.ic_menu_toc));
			addToplevelNode(new MenuNode.Item(ActionCode.SHOW_BOOKMARKS, R.drawable.ic_menu_bookmarks));
			addToplevelNode(new MenuNode.Item(ActionCode.SWITCH_TO_NIGHT_PROFILE, R.drawable.ic_menu_night));
			addToplevelNode(new MenuNode.Item(ActionCode.SWITCH_TO_DAY_PROFILE, R.drawable.ic_menu_day));
			addToplevelNode(new MenuNode.Item(ActionCode.SEARCH, R.drawable.ic_menu_search));
			addToplevelNode(new MenuNode.Item(ActionCode.SEARCH_LOCAL_LIBRARY, R.drawable.ic_menu_search));
			addToplevelNode(new MenuNode.Item(ActionCode.SHARE_BOOK));
			addToplevelNode(new MenuNode.Item(ActionCode.SHOW_PREFERENCES));
			if (!clutterFree) {
				addToplevelNode(new MenuNode.Item(ActionCode.SHOW_BOOK_INFO));
			}
			// FBReader-Android-2: Android 16 ignores setRequestedOrientation on sw >= 600dp (ADR-0005, T19)
			if (allowOrientationLock) {
				final MenuNode.Submenu orientations = new MenuNode.Submenu("screenOrientation");
				orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_SYSTEM));
				orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_SENSOR));
				orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_PORTRAIT));
				orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_LANDSCAPE));
				if (ZLibrary.Instance().supportsAllOrientations()) {
					orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_REVERSE_PORTRAIT));
					orientations.Children.add(new MenuNode.Item(ActionCode.SET_SCREEN_ORIENTATION_REVERSE_LANDSCAPE));
				}
				addToplevelNode(orientations);
			}
			addToplevelNode(new MenuNode.Item(ActionCode.INCREASE_FONT));
			addToplevelNode(new MenuNode.Item(ActionCode.DECREASE_FONT));
			addToplevelNode(new MenuNode.Item(ActionCode.SHOW_NAVIGATION));
			if (!clutterFree) {
				addToplevelNode(new MenuNode.Item(ActionCode.INSTALL_PLUGINS));
				addToplevelNode(new MenuNode.Item(ActionCode.OPEN_WEB_HELP));
			}
			addToplevelNode(new MenuNode.Item(ActionCode.OPEN_START_SCREEN));
			ourNodes = Collections.unmodifiableList(ourNodes);
		}
		return ourNodes;
	}
}
