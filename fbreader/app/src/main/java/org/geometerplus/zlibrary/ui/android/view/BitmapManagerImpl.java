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

package org.geometerplus.zlibrary.ui.android.view;

import android.graphics.*;

import org.geometerplus.zlibrary.core.view.ZLView;
import org.geometerplus.zlibrary.ui.android.view.animation.BitmapManager;

public final class BitmapManagerImpl implements BitmapManager {
	private final int SIZE = 2;
	private final Bitmap[] myBitmaps = new Bitmap[SIZE];
	private final ZLView.PageIndex[] myIndexes = new ZLView.PageIndex[SIZE];

	private int myWidth;
	private int myHeight;

	private final ZLAndroidWidget myWidget;

	public BitmapManagerImpl(ZLAndroidWidget widget) {
		myWidget = widget;
	}

	// FBReader-Android-2: Removed triple UI-thread System.gc(), added >= 1px safety guards,
	// upgraded to ARGB_8888, and synchronized for safe PrepareService off-thread pre-rendering (ADR-0005, T19).
	public synchronized void setSize(int w, int h) {
		final int safeW = Math.max(1, w);
		final int safeH = Math.max(1, h);
		if (myWidth != safeW || myHeight != safeH) {
			myWidth = safeW;
			myHeight = safeH;
			for (int i = 0; i < SIZE; ++i) {
				myBitmaps[i] = null;
				myIndexes[i] = null;
			}
		}
	}

	public synchronized int getWidth() {
		return myWidth;
	}

	public synchronized int getHeight() {
		return myHeight;
	}

	public synchronized Bitmap getBitmap(ZLView.PageIndex index) {
		for (int i = 0; i < SIZE; ++i) {
			if (index == myIndexes[i] && myBitmaps[i] != null) {
				return myBitmaps[i];
			}
		}
		final int safeW = Math.max(1, myWidth);
		final int safeH = Math.max(1, myHeight);
		myWidth = safeW;
		myHeight = safeH;

		final int iIndex = getInternalIndex(index);
		myIndexes[iIndex] = index;
		if (myBitmaps[iIndex] == null
			|| myBitmaps[iIndex].getWidth() != safeW
			|| myBitmaps[iIndex].getHeight() != safeH) {
			myBitmaps[iIndex] = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888);
		}
		if (myWidget != null) {
			myWidget.drawOnBitmap(myBitmaps[iIndex], index);
		}
		return myBitmaps[iIndex];
	}

	public void drawBitmap(Canvas canvas, int x, int y, ZLView.PageIndex index, Paint paint) {
		canvas.drawBitmap(getBitmap(index), x, y, paint);
	}

	private int getInternalIndex(ZLView.PageIndex index) {
		for (int i = 0; i < SIZE; ++i) {
			if (myIndexes[i] == null) {
				return i;
			}
		}
		for (int i = 0; i < SIZE; ++i) {
			if (myIndexes[i] != ZLView.PageIndex.current) {
				return i;
			}
		}
		throw new RuntimeException("That's impossible");
	}

	synchronized void reset() {
		for (int i = 0; i < SIZE; ++i) {
			myIndexes[i] = null;
		}
	}

	synchronized void shift(boolean forward) {
		for (int i = 0; i < SIZE; ++i) {
			if (myIndexes[i] == null) {
				continue;
			}
			myIndexes[i] = forward ? myIndexes[i].getPrevious() : myIndexes[i].getNext();
		}
	}
}
