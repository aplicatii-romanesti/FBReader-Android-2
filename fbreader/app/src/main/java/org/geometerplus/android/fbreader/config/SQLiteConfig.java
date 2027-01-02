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

import java.util.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteDoneException;
import android.database.sqlite.SQLiteStatement;
import android.util.Log;

import org.geometerplus.zlibrary.core.options.Config;

import org.geometerplus.android.fbreader.api.FBReaderIntents;

public final class SQLiteConfig extends ConfigInterface.Stub {
	private static final String TAG = "SQLiteConfig";
	private static final Object ourInstanceLock = new Object();
	@SuppressLint("StaticFieldLeak")
	private static SQLiteConfig ourInstance;

	public static SQLiteConfig getInstance(Context context) {
		synchronized (ourInstanceLock) {
			final Context appContext = context.getApplicationContext() != null
				? context.getApplicationContext()
				: context;
			if (ourInstance == null
				|| ourInstance.myContext != appContext
				|| !ourInstance.myDatabase.isOpen()) {
				ourInstance = new SQLiteConfig(appContext);
			}
			return ourInstance;
		}
	}

	private final Context myContext;

	private final SQLiteDatabase myDatabase;
	private final SQLiteStatement myGetValueStatement;
	private final SQLiteStatement mySetValueStatement;
	private final SQLiteStatement myUnsetValueStatement;
	private final SQLiteStatement myDeleteGroupStatement;

	public SQLiteConfig(Context context) {
		final Context appContext = context.getApplicationContext();
		myContext = appContext != null ? appContext : context;
		myDatabase = myContext.openOrCreateDatabase("config.db", Context.MODE_PRIVATE, null);
		// FBReader-Android-2: WAL mode allows safe concurrent reads even if :crash process opens config.db (ADR-0007, T18)
		myDatabase.enableWriteAheadLogging();
		switch (myDatabase.getVersion()) {
			case 0:
				myDatabase.execSQL("CREATE TABLE IF NOT EXISTS config (groupName VARCHAR, name VARCHAR, value VARCHAR, PRIMARY KEY(groupName, name) )");
				break;
			case 1:
				myDatabase.beginTransaction();
				SQLiteStatement removeStatement = myDatabase.compileStatement(
					"DELETE FROM config WHERE name = ? AND groupName LIKE ?"
				);
				removeStatement.bindString(2, "/%");
				removeStatement.bindString(1, "Size"); removeStatement.execute();
				removeStatement.bindString(1, "Title"); removeStatement.execute();
				removeStatement.bindString(1, "Language"); removeStatement.execute();
				removeStatement.bindString(1, "Encoding"); removeStatement.execute();
				removeStatement.bindString(1, "AuthorSortKey"); removeStatement.execute();
				removeStatement.bindString(1, "AuthorDisplayName"); removeStatement.execute();
				removeStatement.bindString(1, "EntriesNumber"); removeStatement.execute();
				removeStatement.bindString(1, "TagList"); removeStatement.execute();
				removeStatement.bindString(1, "Sequence"); removeStatement.execute();
				removeStatement.bindString(1, "Number in seq"); removeStatement.execute();
				myDatabase.execSQL(
					"DELETE FROM config WHERE name LIKE 'Entry%' AND groupName LIKE '/%'"
				);
				myDatabase.setTransactionSuccessful();
				myDatabase.endTransaction();
				myDatabase.execSQL("VACUUM");
				break;
		}
		myDatabase.setVersion(2);
		myGetValueStatement = myDatabase.compileStatement("SELECT value FROM config WHERE groupName = ? AND name = ?");
		mySetValueStatement = myDatabase.compileStatement("INSERT OR REPLACE INTO config (groupName, name, value) VALUES (?, ?, ?)");
		myUnsetValueStatement = myDatabase.compileStatement("DELETE FROM config WHERE groupName = ? AND name = ?");
		myDeleteGroupStatement = myDatabase.compileStatement("DELETE FROM config WHERE groupName = ?");
	}

	@Override
	synchronized public List<String> listGroups() {
		final LinkedList<String> list = new LinkedList<String>();
		final Cursor cursor = myDatabase.rawQuery("SELECT DISTINCT groupName FROM config", null);
		while (cursor.moveToNext()) {
			list.add(cursor.getString(0));
		}
		cursor.close();
		return list;
	}

	@Override
	synchronized public List<String> listNames(String group) {
		final LinkedList<String> list = new LinkedList<String>();
		final Cursor cursor = myDatabase.rawQuery("SELECT name FROM config WHERE groupName = ?", new String[] { group });
		while (cursor.moveToNext()) {
			list.add(cursor.getString(0));
		}
		cursor.close();
		return list;
	}

	@Override
	synchronized public void removeGroup(String name) {
		myDeleteGroupStatement.bindString(1, name);
		try {
			myDeleteGroupStatement.execute();
		} catch (SQLException e) {
			Log.w(TAG, "Failed to remove config group: " + name, e);
		}
	}

	synchronized Map<String,String> requestAllValuesForGroupMap(String group) {
		final Map<String,String> values = new HashMap<String,String>();
		try {
			final Cursor cursor = myDatabase.rawQuery(
				"SELECT name,value FROM config WHERE groupName = ?",
				new String[] { group }
			);
			try {
				while (cursor.moveToNext()) {
					values.put(cursor.getString(0), cursor.getString(1));
				}
			} finally {
				cursor.close();
			}
		} catch (SQLException e) {
			Log.w(TAG, "Failed to read config values for group: " + group, e);
		}
		return values;
	}

	@Override
	synchronized public List<String> requestAllValuesForGroup(String group) {
		try {
			final List<String> pairs = new LinkedList<String>();
			final Cursor cursor = myDatabase.rawQuery(
				"SELECT name,value FROM config WHERE groupName = ?",
				new String[] { group }
			);
			try {
				while (cursor.moveToNext()) {
					pairs.add(cursor.getString(0) + "\000" + cursor.getString(1));
				}
			} finally {
				cursor.close();
			}
			return pairs;
		} catch (SQLException e) {
			Log.w(TAG, "Failed to list config values for group: " + group, e);
			return Collections.emptyList();
		}
	}

	@Override
	synchronized public String getValue(String group, String name) {
		myGetValueStatement.bindString(1, group);
		myGetValueStatement.bindString(2, name);
		try {
			return myGetValueStatement.simpleQueryForString();
		} catch (SQLiteDoneException e) {
			return null;
		} catch (SQLException e) {
			Log.w(TAG, "Failed to read config value " + group + "/" + name, e);
			return null;
		}
	}

	@Override
	public void setValue(String group, String name, String value) {
		setValueInternal(group, name, value, true);
	}

	synchronized void setValueInternal(String group, String name, String value, boolean notifyExternal) {
		mySetValueStatement.bindString(1, group);
		mySetValueStatement.bindString(2, name);
		mySetValueStatement.bindString(3, value);
		try {
			mySetValueStatement.execute();
			if (notifyExternal) {
				final Config instance = Config.Instance();
				if (instance instanceof InProcessConfig) {
					((InProcessConfig)instance).syncExternalChange(group, name, value);
				}
				sendChangeEvent(group, name, value);
			}
		} catch (SQLException e) {
			Log.w(TAG, "Failed to write config value " + group + "/" + name, e);
		}
	}

	@Override
	public void unsetValue(String group, String name) {
		unsetValueInternal(group, name, true);
	}

	synchronized void unsetValueInternal(String group, String name, boolean notifyExternal) {
		myUnsetValueStatement.bindString(1, group);
		myUnsetValueStatement.bindString(2, name);
		try {
			myUnsetValueStatement.execute();
			if (notifyExternal) {
				final Config instance = Config.Instance();
				if (instance instanceof InProcessConfig) {
					((InProcessConfig)instance).syncExternalChange(group, name, null);
				}
				sendChangeEvent(group, name, null);
			}
		} catch (SQLException e) {
			Log.w(TAG, "Failed to unset config value " + group + "/" + name, e);
		}
	}

	private void sendChangeEvent(String group, String name, String value) {
		// FBReader-Android-2: Scope internal config change broadcast to DEFAULT_PACKAGE (ADR-0004, T06)
		myContext.sendBroadcast(
			new Intent(FBReaderIntents.Event.CONFIG_OPTION_CHANGE)
				.setPackage(FBReaderIntents.DEFAULT_PACKAGE)
				.putExtra("group", group)
				.putExtra("name", name)
				.putExtra("value", value)
		);
	}
}
