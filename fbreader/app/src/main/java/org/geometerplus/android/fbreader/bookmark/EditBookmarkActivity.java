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

package org.geometerplus.android.fbreader.bookmark;

import java.util.ArrayList;
import java.util.List;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import yuku.ambilwarna.widget.AmbilWarnaPrefWidgetView;

import org.fbreader.util.android.ViewUtil;
import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.android.util.WindowInsetsUtil;
import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.book.BookEvent;
import org.geometerplus.fbreader.book.Bookmark;
import org.geometerplus.fbreader.book.BookmarkUtil;
import org.geometerplus.fbreader.book.HighlightingStyle;
import org.geometerplus.fbreader.book.IBookCollection;
import org.geometerplus.zlibrary.core.options.ZLStringOption;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.ui.android.R;

public class EditBookmarkActivity extends AppCompatActivity implements IBookCollection.Listener<Book> {
	private static final String[] TAB_IDS = { "text", "style", "delete" };

	private final ZLResource myResource = ZLResource.resource("editBookmark");
	private final BookCollectionShadow myCollection = new BookCollectionShadow();
	private Bookmark myBookmark;
	private StyleListAdapter myStylesAdapter;
	private RecyclerView myStylesList;

	@Override
	public void onCreate(Bundle bundle) {
		super.onCreate(bundle);
		supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
		setContentView(R.layout.edit_bookmark);

		myBookmark = FBReaderIntents.getBookmarkExtra(getIntent());
		if (myBookmark == null) {
			finish();
			return;
		}

		final DisplayMetrics dm = getResources().getDisplayMetrics();
		final int width = Math.min(
			(int)TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 500, dm),
			dm.widthPixels * 9 / 10
		);
		final int height = Math.min(
			(int)TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 350, dm),
			dm.heightPixels * 9 / 10
		);

		final View rootContainer = findViewById(R.id.edit_bookmark_tabhost);
		rootContainer.setLayoutParams(new FrameLayout.LayoutParams(
			new ViewGroup.LayoutParams(width, height)
		));
		WindowInsetsUtil.applyBottomOverlayPadding(rootContainer);

		// Build the 3 tab page views cleanly
		final View textTabView = buildTextTabView();
		myStylesList = new RecyclerView(this);
		myStylesList.setId(R.id.edit_bookmark_content_style);
		myStylesList.setLayoutParams(new ViewGroup.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.MATCH_PARENT
		));
		myStylesList.setLayoutManager(new LinearLayoutManager(this));
		myStylesList.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		final View deleteTabView = buildDeleteTabView();

		final List<View> pages = new ArrayList<>();
		pages.add(textTabView);
		pages.add(myStylesList);
		pages.add(deleteTabView);

		final TabLayout tabLayout = (TabLayout)findViewById(R.id.edit_bookmark_tabs);
		final ViewPager2 pager = (ViewPager2)findViewById(R.id.edit_bookmark_pager);
		pager.setOffscreenPageLimit(pages.size());
		pager.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
			@NonNull
			@Override
			public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
				final FrameLayout container = new FrameLayout(parent.getContext());
				container.setLayoutParams(new ViewGroup.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT
				));
				return new RecyclerView.ViewHolder(container) { };
			}

			@Override
			public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
				final FrameLayout container = (FrameLayout)holder.itemView;
				container.removeAllViews();
				final View page = pages.get(position);
				if (page.getParent() instanceof ViewGroup) {
					((ViewGroup)page.getParent()).removeView(page);
				}
				container.addView(page);
			}

			@Override
			public int getItemCount() {
				return pages.size();
			}
		});

		new TabLayoutMediator(tabLayout, pager, new TabLayoutMediator.TabConfigurationStrategy() {
			@Override
			public void onConfigureTab(@NonNull TabLayout.Tab tab, int position) {
				tab.setText(myResource.getResource(TAB_IDS[position]).getValue());
			}
		}).attach();

		final ZLStringOption currentTabOption =
			new ZLStringOption("LookNFeel", "EditBookmark", "text");
		final String savedTab = currentTabOption.getValue();
		int initialIndex = 0;
		for (int i = 0; i < TAB_IDS.length; i++) {
			if (TAB_IDS[i].equals(savedTab)) {
				initialIndex = i;
				break;
			}
		}
		pager.setCurrentItem(initialIndex, false);
		pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
			@Override
			public void onPageSelected(int position) {
				final String tag = TAB_IDS[position];
				if (!"delete".equals(tag)) {
					currentTabOption.setValue(tag);
				}
			}
		});
	}

	private View buildTextTabView() {
		final LinearLayout layout = new LinearLayout(this);
		layout.setId(R.id.edit_bookmark_content_text);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setLayoutParams(new ViewGroup.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.MATCH_PARENT
		));

		final int margin = Math.round(8 * getResources().getDisplayMetrics().density);
		final EditText editor = new EditText(this);
		editor.setId(R.id.edit_bookmark_text);
		final LinearLayout.LayoutParams editorLp = new LinearLayout.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.WRAP_CONTENT
		);
		editorLp.setMargins(margin, margin, margin, margin);
		editor.setLayoutParams(editorLp);
		editor.setSingleLine(false);
		editor.setGravity(Gravity.START | Gravity.TOP);
		editor.setText(myBookmark.getText());
		final int len = editor.getText().length();
		editor.setSelection(len, len);
		layout.addView(editor);

		final Button saveTextButton = new Button(this);
		saveTextButton.setId(R.id.edit_bookmark_save_text_button);
		final LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
			ViewGroup.LayoutParams.WRAP_CONTENT,
			ViewGroup.LayoutParams.WRAP_CONTENT
		);
		btnLp.gravity = Gravity.CENTER_HORIZONTAL;
		saveTextButton.setLayoutParams(btnLp);
		saveTextButton.setSingleLine(true);
		saveTextButton.setEnabled(false);
		saveTextButton.setText(myResource.getResource("saveText").getValue());
		saveTextButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				myCollection.bindToService(EditBookmarkActivity.this, new Runnable() {
					public void run() {
						myBookmark.setText(editor.getText().toString());
						myCollection.saveBookmark(myBookmark);
						saveTextButton.setEnabled(false);
					}
				});
			}
		});
		editor.addTextChangedListener(new TextWatcher() {
			@Override
			public void onTextChanged(CharSequence sequence, int start, int before, int count) {
				final String originalText = myBookmark.getText();
				saveTextButton.setEnabled(!originalText.equals(editor.getText().toString()));
			}

			@Override
			public void beforeTextChanged(CharSequence s, int start, int count, int after) {
			}

			@Override
			public void afterTextChanged(Editable s) {
			}
		});
		layout.addView(saveTextButton);
		return layout;
	}

	private View buildDeleteTabView() {
		final RelativeLayout layout = new RelativeLayout(this);
		layout.setId(R.id.edit_bookmark_content_delete);
		layout.setLayoutParams(new ViewGroup.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.MATCH_PARENT
		));

		final Button deleteButton = new Button(this);
		deleteButton.setId(R.id.edit_bookmark_delete_button);
		final RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
			ViewGroup.LayoutParams.WRAP_CONTENT,
			ViewGroup.LayoutParams.WRAP_CONTENT
		);
		lp.addRule(RelativeLayout.CENTER_IN_PARENT);
		deleteButton.setLayoutParams(lp);
		deleteButton.setText(myResource.getResource("deleteBookmark").getValue());
		deleteButton.setOnClickListener(new View.OnClickListener() {
			@Override
			public void onClick(View view) {
				myCollection.bindToService(EditBookmarkActivity.this, new Runnable() {
					public void run() {
						myCollection.deleteBookmark(myBookmark);
						finish();
					}
				});
			}
		});
		layout.addView(deleteButton);
		return layout;
	}

	@Override
	protected void onStart() {
		super.onStart();

		myCollection.bindToService(this, new Runnable() {
			public void run() {
				if (isFinishing() || isDestroyed() || myBookmark == null) {
					return;
				}
				final List<HighlightingStyle> styles = myCollection.highlightingStyles();
				if (styles.isEmpty()) {
					finish();
					return;
				}
				myStylesAdapter = new StyleListAdapter(styles);
				if (myStylesList != null) {
					myStylesList.setAdapter(myStylesAdapter);
				}
				myCollection.addListener(EditBookmarkActivity.this);
			}
		});
	}

	@Override
	protected void onDestroy() {
		myCollection.unbind();
		super.onDestroy();
	}

	@Override
	public void onBookEvent(BookEvent event, Book book) {
		if (event == BookEvent.BookmarkStyleChanged && myStylesAdapter != null) {
			runOnUiThread(new Runnable() {
				@Override
				public void run() {
					myStylesAdapter.setStyleList(myCollection.highlightingStyles());
				}
			});
		}
	}

	@Override
	public void onBuildEvent(IBookCollection.Status status) {
	}

	private class StyleListAdapter extends RecyclerView.Adapter<StyleListAdapter.ViewHolder> {
		private final List<HighlightingStyle> myStyles;

		class ViewHolder extends RecyclerView.ViewHolder {
			final CheckBox checkBox;
			final AmbilWarnaPrefWidgetView colorView;
			final TextView titleView;
			final Button editButton;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				checkBox = (CheckBox)ViewUtil.findView(itemView, R.id.style_item_checkbox);
				colorView = (AmbilWarnaPrefWidgetView)ViewUtil.findView(itemView, R.id.style_item_color);
				titleView = ViewUtil.findTextView(itemView, R.id.style_item_title);
				editButton = (Button)ViewUtil.findView(itemView, R.id.style_item_edit_button);
			}
		}

		StyleListAdapter(List<HighlightingStyle> styles) {
			myStyles = new ArrayList<>(styles);
		}

		public synchronized void setStyleList(List<HighlightingStyle> styles) {
			myStyles.clear();
			myStyles.addAll(styles);
			notifyDataSetChanged();
		}

		@Override
		public synchronized int getItemCount() {
			return myStyles.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.style_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
			final HighlightingStyle style;
			synchronized (this) {
				style = myStyles.get(position);
			}

			holder.checkBox.setChecked(style.Id == myBookmark.getStyleId());
			holder.colorView.setVisibility(View.VISIBLE);
			BookmarksUtil.setupColorView(holder.colorView, style);
			holder.titleView.setText(BookmarkUtil.getStyleName(style));

			holder.editButton.setVisibility(View.VISIBLE);
			holder.editButton.setText(myResource.getResource("editStyle").getValue());
			holder.editButton.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View view) {
					startActivity(
						new Intent(EditBookmarkActivity.this, EditStyleActivity.class)
							.putExtra(EditStyleActivity.STYLE_ID_KEY, style.Id)
					);
				}
			});

			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					myCollection.bindToService(EditBookmarkActivity.this, new Runnable() {
						public void run() {
							myBookmark.setStyleId(style.Id);
							myCollection.setDefaultHighlightingStyleId(style.Id);
							myCollection.saveBookmark(myBookmark);
						}
					});
					notifyDataSetChanged();
				}
			});
		}
	}
}
