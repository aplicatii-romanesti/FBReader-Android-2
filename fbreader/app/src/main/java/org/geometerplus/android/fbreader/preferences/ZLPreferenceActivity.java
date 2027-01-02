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

package org.geometerplus.android.fbreader.preferences;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import org.geometerplus.zlibrary.core.options.Config;
import org.geometerplus.zlibrary.core.options.ZLBooleanOption;
import org.geometerplus.zlibrary.core.options.ZLColorOption;
import org.geometerplus.zlibrary.core.options.ZLEnumOption;
import org.geometerplus.zlibrary.core.options.ZLIntegerRangeOption;
import org.geometerplus.zlibrary.core.resources.ZLResource;

import org.geometerplus.android.util.OrientationUtil;
import org.geometerplus.android.util.WindowInsetsUtil;

abstract class ZLPreferenceActivity extends AppCompatActivity
	implements PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

	public static String SCREEN_KEY = "screen";
	private static final String FRAGMENT_TAG = "zl_preference_fragment";

	private final HashMap<String, Screen> myScreenMap = new HashMap<>();
	private final Deque<PreferenceScreen> myScreenBackStack = new ArrayDeque<>();
	private ZLPreferenceFragment myFragment;
	private PreferenceScreen myScreen;
	private OnBackPressedCallback myBackPressedCallback;
	final ZLResource Resource;

	public static class ZLPreferenceFragment extends PreferenceFragmentCompat {
		@Override
		public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
			if (getActivity() instanceof ZLPreferenceActivity) {
				((ZLPreferenceActivity)getActivity()).onPreferenceFragmentReady(this);
			}
		}

		@Override
		public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
			super.onViewCreated(view, savedInstanceState);
			final RecyclerView listView = getListView();
			if (listView != null) {
				WindowInsetsUtil.applyListViewInsets(listView, false, true);
			}
		}
	}

	protected class Screen {
		public final ZLResource Resource;
		private final PreferenceScreen myScreen;

		private Screen(ZLResource root, String resourceKey) {
			Resource = root.getResource(resourceKey);
			myScreen = myFragment.getPreferenceManager().createPreferenceScreen(ZLPreferenceActivity.this);
			myScreen.setKey(resourceKey);
			myScreen.setPersistent(false);
			myScreen.setIconSpaceReserved(false);
			myScreen.setTitle(Resource.getValue());
			final ZLResource summaryResource = Resource.getResource("summary");
			if (summaryResource.hasValue()) {
				myScreen.setSummary(summaryResource.getValue());
			}
		}

		public void setSummary(CharSequence summary) {
			myScreen.setSummary(summary);
		}

		public Screen createPreferenceScreen(String resourceKey) {
			final Screen screen = new Screen(Resource, resourceKey);
			myScreen.addPreference(screen.myScreen);
			return screen;
		}

		public Preference addPreference(Preference preference) {
			preference.setPersistent(false);
			preference.setIconSpaceReserved(false);
			myScreen.addPreference(preference);
			return preference;
		}

		public Preference addOption(ZLBooleanOption option, String resourceKey) {
			return addPreference(new ZLBooleanPreference(
				ZLPreferenceActivity.this, option, Resource.getResource(resourceKey)
			));
		}

		public Preference addOption(ZLColorOption option, String resourceKey) {
			return addPreference(new ZLColorPreference(
				ZLPreferenceActivity.this, Resource, resourceKey, option
			));
		}

		public Preference addOption(ZLIntegerRangeOption option, String resourceKey) {
			return addPreference(new ZLIntegerRangePreference(
				ZLPreferenceActivity.this, Resource.getResource(resourceKey), option
			));
		}

		public <T extends Enum<T>> Preference addOption(ZLEnumOption<T> option, String key) {
			return addPreference(
				new ZLEnumPreference<T>(ZLPreferenceActivity.this, option, Resource.getResource(key))
			);
		}

		public <T extends Enum<T>> Preference addOption(ZLEnumOption<T> option, String key, String valuesKey) {
			return addPreference(
				new ZLEnumPreference<T>(ZLPreferenceActivity.this, option, Resource.getResource(key), Resource.getResource(valuesKey))
			);
		}
	}

	ZLPreferenceActivity(String resourceKey) {
		Resource = ZLResource.resource(resourceKey);
	}

	Screen createPreferenceScreen(String resourceKey) {
		final Screen screen = new Screen(Resource, resourceKey);
		myScreenMap.put(resourceKey, screen);
		myScreen.addPreference(screen.myScreen);
		return screen;
	}

	public Preference addPreference(Preference preference) {
		if (myScreen != null) {
			preference.setPersistent(false);
			preference.setIconSpaceReserved(false);
			myScreen.addPreference(preference);
		}
		return preference;
	}

	public Preference addOption(ZLBooleanOption option, String resourceKey) {
		final ZLBooleanPreference preference =
			new ZLBooleanPreference(ZLPreferenceActivity.this, option, Resource.getResource(resourceKey));
		return addPreference(preference);
	}

	protected abstract void init(Intent intent);

	@Override
	protected void onCreate(Bundle bundle) {
		super.onCreate(bundle);

		Thread.setDefaultUncaughtExceptionHandler(
			new org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler(this)
		);

		final ActionBar actionBar = getSupportActionBar();
		if (actionBar != null) {
			actionBar.setDisplayHomeAsUpEnabled(true);
		}

		myBackPressedCallback = new OnBackPressedCallback(false) {
			@Override
			public void handleOnBackPressed() {
				if (!popPreferenceScreen()) {
					setEnabled(false);
					getOnBackPressedDispatcher().onBackPressed();
				}
			}
		};
		getOnBackPressedDispatcher().addCallback(this, myBackPressedCallback);

		if (bundle == null) {
			myFragment = new ZLPreferenceFragment();
			getSupportFragmentManager()
				.beginTransaction()
				.replace(android.R.id.content, myFragment, FRAGMENT_TAG)
				.commitNow();
		} else {
			myFragment = (ZLPreferenceFragment)getSupportFragmentManager().findFragmentByTag(FRAGMENT_TAG);
			if (myFragment == null) {
				myFragment = new ZLPreferenceFragment();
				getSupportFragmentManager()
					.beginTransaction()
					.replace(android.R.id.content, myFragment, FRAGMENT_TAG)
					.commitNow();
			}
		}
	}

	private void onPreferenceFragmentReady(final ZLPreferenceFragment fragment) {
		myFragment = fragment;
		myScreenMap.clear();
		myScreenBackStack.clear();
		myScreen = fragment.getPreferenceManager().createPreferenceScreen(this);
		myScreen.setTitle(Resource.getValue());

		final Intent intent = getIntent();
		final Uri data = intent != null ? intent.getData() : null;
		final String screenId;
		if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())
				&& data != null && "fbreader-preferences".equals(data.getScheme())) {
			screenId = data.getEncodedSchemeSpecificPart();
		} else {
			screenId = intent != null ? intent.getStringExtra(SCREEN_KEY) : null;
		}

		Config.Instance().runOnConnect(new Runnable() {
			public void run() {
				if (isFinishing() || isDestroyed()) {
					return;
				}
				init(intent);
				final Screen screen = myScreenMap.get(screenId);
				final PreferenceScreen target = screen != null ? screen.myScreen : myScreen;
				myFragment.setPreferenceScreen(target);
				updateScreenTitle(target);
			}
		});
	}

	@Override
	public boolean onPreferenceStartScreen(@NonNull PreferenceFragmentCompat caller, @NonNull PreferenceScreen pref) {
		final PreferenceScreen current = caller.getPreferenceScreen();
		if (current != null) {
			myScreenBackStack.push(current);
		}
		caller.setPreferenceScreen(pref);
		updateScreenTitle(pref);
		if (myBackPressedCallback != null) {
			myBackPressedCallback.setEnabled(!myScreenBackStack.isEmpty());
		}
		return true;
	}

	private boolean popPreferenceScreen() {
		if (myScreenBackStack.isEmpty() || myFragment == null) {
			return false;
		}
		final PreferenceScreen previous = myScreenBackStack.pop();
		myFragment.setPreferenceScreen(previous);
		updateScreenTitle(previous);
		if (myBackPressedCallback != null) {
			myBackPressedCallback.setEnabled(!myScreenBackStack.isEmpty());
		}
		return true;
	}

	private void updateScreenTitle(PreferenceScreen screen) {
		if (screen != null && screen.getTitle() != null && screen.getTitle().length() > 0) {
			setTitle(screen.getTitle());
		} else if (Resource.hasValue()) {
			setTitle(Resource.getValue());
		}
	}

	@Override
	public boolean onOptionsItemSelected(@NonNull MenuItem item) {
		if (item.getItemId() == android.R.id.home) {
			if (!popPreferenceScreen()) {
				finish();
			}
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	@Override
	protected void onStart() {
		super.onStart();
		OrientationUtil.setOrientation(this, getIntent());
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		OrientationUtil.setOrientation(this, intent);
	}
}
