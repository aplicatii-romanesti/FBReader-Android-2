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

package org.geometerplus.android.fbreader.config;

import java.util.List;
import java.util.Map;

import android.content.Context;

import org.geometerplus.zlibrary.core.options.Config;

/**
 * Synchronous, thread-safe in-process {@link Config} backed directly by the
 * singleton WAL-enabled {@link SQLiteConfig} (`config.db`) (ADR-0007, T18).
 *
 * <p>Initialized in {@code FBReaderApplication.onCreate()} before any Activity
 * runs, eliminating {@code ConfigShadow} cold-read {@code NotAvailableException}
 * races and stale cross-process {@code SharedPreferences} bugs.
 */
public final class InProcessConfig extends Config {
	private final Context myContext;
	private final SQLiteConfig mySQLiteConfig;

	public InProcessConfig(Context context) {
		super();
		final Context appContext = context.getApplicationContext();
		myContext = appContext != null ? appContext : context;
		mySQLiteConfig = SQLiteConfig.getInstance(myContext);
	}

	@Override
	public boolean isInitialized() {
		return true;
	}

	@Override
	public void runOnConnect(Runnable runnable) {
		if (runnable != null) {
			runnable.run();
		}
	}

	@Override
	public List<String> listGroups() {
		return mySQLiteConfig.listGroups();
	}

	@Override
	public List<String> listNames(String group) {
		return mySQLiteConfig.listNames(group);
	}

	@Override
	public void removeGroup(String name) {
		clearCachedGroup(name);
		mySQLiteConfig.removeGroup(name);
	}

	@Override
	public boolean getSpecialBooleanValue(String name, boolean defaultValue) {
		return myContext.getSharedPreferences("fbreader.ui", Context.MODE_PRIVATE)
			.getBoolean(name, defaultValue);
	}

	@Override
	public void setSpecialBooleanValue(String name, boolean value) {
		myContext.getSharedPreferences("fbreader.ui", Context.MODE_PRIVATE).edit()
			.putBoolean(name, value).commit();
	}

	@Override
	public String getSpecialStringValue(String name, String defaultValue) {
		return myContext.getSharedPreferences("fbreader.ui", Context.MODE_PRIVATE)
			.getString(name, defaultValue);
	}

	@Override
	public void setSpecialStringValue(String name, String value) {
		myContext.getSharedPreferences("fbreader.ui", Context.MODE_PRIVATE).edit()
			.putString(name, value).commit();
	}

	@Override
	protected String getValueInternal(String group, String name) {
		return mySQLiteConfig.getValue(group, name);
	}

	@Override
	protected void setValueInternal(String group, String name, String value) {
		mySQLiteConfig.setValueInternal(group, name, value, false);
	}

	@Override
	protected void unsetValueInternal(String group, String name) {
		mySQLiteConfig.unsetValueInternal(group, name, false);
	}

	@Override
	protected Map<String,String> requestAllValuesForGroupInternal(String group) {
		return mySQLiteConfig.requestAllValuesForGroupMap(group);
	}

	void syncExternalChange(String group, String name, String value) {
		setToCache(group, name, value);
	}
}
