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

//import android.support.multidex.MultiDexApplication; //FBReader-Android-2 - before sdk 21
import android.app.Application; //FBReader-Android-2 - after sdk 21
import org.geometerplus.zlibrary.core.options.Config;
import org.geometerplus.zlibrary.ui.android.image.ZLAndroidImageManager;

import org.geometerplus.fbreader.BrandConfig;
import org.geometerplus.fbreader.Paths;
import org.geometerplus.android.fbreader.config.ConfigShadow;

public abstract class ZLAndroidApplication extends Application { //MultiDexApplication { //FBReader-Android-2 sdk 21 and above
	private ZLAndroidLibrary myLibrary;
	private Config myConfig;

	@Override
	public void onCreate() {
		super.onCreate();

		// FBReader-Android-2: Install single application-scoped UncaughtExceptionHandler before services/activities start;
		// skip inside the isolated :crash process to avoid recursive crash loops (T26 / F-OBS-03).
		final String processName = Application.getProcessName();
		if (processName == null || !processName.endsWith(":crash")) {
			Thread.setDefaultUncaughtExceptionHandler(new UncaughtExceptionHandler(this));
		}

		// Initialize declarative brand configuration and app-private Books directory before any service or Path access
		BrandConfig.init(this);
		Paths.init(this);

		myConfig = createConfig();
		new ZLAndroidImageManager();
		myLibrary = new ZLAndroidLibrary(this);
	}

	protected Config createConfig() {
		return new ConfigShadow(this);
	}

	public final ZLAndroidLibrary library() {
		return myLibrary;
	}
}
