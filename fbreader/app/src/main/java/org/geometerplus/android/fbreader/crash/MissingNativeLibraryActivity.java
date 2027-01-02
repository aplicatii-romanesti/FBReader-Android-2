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

package org.geometerplus.android.fbreader.crash;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.error.BugReportActivity;
import org.geometerplus.zlibrary.ui.android.error.ErrorKeys;

import org.geometerplus.android.fbreader.util.SimpleDialogActivity;

public class MissingNativeLibraryActivity extends SimpleDialogActivity implements ErrorKeys {
	@Override
	protected void onCreate(Bundle bundle) {
		super.onCreate(bundle);

		final ZLResource resource = ZLResource.resource("crash").getResource("missingNativeLibrary");

		setTitle(resource.getResource("title").getValue());
		textView().setText(resource.getResource("text").getValue());
		okButton().setOnClickListener(finishListener());

		final String stackTrace = getIntent() != null ? getIntent().getStringExtra(STACKTRACE) : null;
		if (stackTrace != null && !stackTrace.isEmpty()) {
			cancelButton().setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final Intent reportIntent = new Intent(MissingNativeLibraryActivity.this, BugReportActivity.class);
					reportIntent.putExtras(getIntent());
					startActivity(reportIntent);
					finish();
				}
			});
			setButtonTexts("ok", "sendReport");
		} else {
			setButtonTexts("ok", null);
		}
	}
}
