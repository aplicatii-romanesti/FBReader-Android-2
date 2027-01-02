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
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import android.app.SearchManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import yuku.ambilwarna.widget.AmbilWarnaPrefWidgetView;

import org.fbreader.util.android.ViewUtil;

import org.geometerplus.zlibrary.core.options.ZLStringOption;
import org.geometerplus.zlibrary.core.resources.ZLResource;
import org.geometerplus.zlibrary.core.util.MiscUtil;
import org.geometerplus.zlibrary.ui.android.R;

import org.geometerplus.fbreader.book.Book;
import org.geometerplus.fbreader.book.BookEvent;
import org.geometerplus.fbreader.book.Bookmark;
import org.geometerplus.fbreader.book.BookmarkQuery;
import org.geometerplus.fbreader.book.HighlightingStyle;
import org.geometerplus.fbreader.book.IBookCollection;

import org.geometerplus.android.fbreader.FBReader;
import org.geometerplus.android.fbreader.api.FBReaderIntents;
import org.geometerplus.android.fbreader.libraryService.BookCollectionShadow;
import org.geometerplus.android.util.OrientationUtil;
import org.geometerplus.android.util.UIMessageUtil;
import org.geometerplus.android.util.WindowInsetsUtil;

public class BookmarksActivity extends AppCompatActivity implements IBookCollection.Listener<Book> {
	private static final String[] TAB_TAGS = { "thisBook", "allBooks", "search" };

	private View myRootContainer;
	private TabLayout myTabLayout;
	private ViewPager2 myViewPager;

	private RecyclerView myThisBookList;
	private RecyclerView myAllBooksList;
	private RecyclerView mySearchResultsList;

	private final Map<Integer, HighlightingStyle> myStyles =
		Collections.synchronizedMap(new HashMap<Integer, HighlightingStyle>());

	private final BookCollectionShadow myCollection = new BookCollectionShadow();
	private volatile Book myBook;
	private volatile Bookmark myBookmark;

	private final Comparator<Bookmark> myComparator = new Bookmark.ByTimeComparator();

	private volatile BookmarksAdapter myThisBookAdapter;
	private volatile BookmarksAdapter myAllBooksAdapter;
	private volatile BookmarksAdapter mySearchResultsAdapter;

	private final ZLResource myResource = ZLResource.resource("bookmarksView");
	private final ZLStringOption myBookmarkSearchPatternOption =
		new ZLStringOption("BookmarkSearch", "Pattern", "");

	private final Object myBookmarksLock = new Object();

	private RecyclerView createBookmarksRecyclerView(int id) {
		final RecyclerView rv = new RecyclerView(this);
		rv.setId(id);
		rv.setLayoutParams(new ViewGroup.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.MATCH_PARENT
		));
		rv.setLayoutManager(new LinearLayoutManager(this));
		rv.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
		rv.setClipToPadding(false);
		return rv;
	}

	@Override
	public void onCreate(Bundle bundle) {
		super.onCreate(bundle);

		Thread.setDefaultUncaughtExceptionHandler(
			new org.geometerplus.zlibrary.ui.android.library.UncaughtExceptionHandler(this)
		);
		setContentView(R.layout.bookmarks);
		setDefaultKeyMode(DEFAULT_KEYS_SEARCH_LOCAL);

		final SearchManager manager = (SearchManager)getSystemService(SEARCH_SERVICE);
		if (manager != null) {
			manager.setOnCancelListener(null);
		}

		myRootContainer = findViewById(R.id.bookmarks_tabhost);
		myTabLayout = (TabLayout)findViewById(R.id.bookmarks_tabs);
		myViewPager = (ViewPager2)findViewById(R.id.bookmarks_pager);

		myThisBookList = createBookmarksRecyclerView(R.id.bookmarks_this_book);
		myAllBooksList = createBookmarksRecyclerView(R.id.bookmarks_all_books);
		mySearchResultsList = createBookmarksRecyclerView(R.id.bookmarks_search_results);

		final List<RecyclerView> pages = new ArrayList<>();
		pages.add(myThisBookList);
		pages.add(myAllBooksList);
		pages.add(mySearchResultsList);

		myViewPager.setOffscreenPageLimit(pages.size());
		myViewPager.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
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
				final RecyclerView pageView = pages.get(position);
				if (pageView.getParent() instanceof ViewGroup) {
					((ViewGroup)pageView.getParent()).removeView(pageView);
				}
				container.addView(pageView);
			}

			@Override
			public int getItemCount() {
				return pages.size();
			}
		});

		new TabLayoutMediator(myTabLayout, myViewPager, new TabLayoutMediator.TabConfigurationStrategy() {
			@Override
			public void onConfigureTab(@NonNull TabLayout.Tab tab, int position) {
				tab.setText(myResource.getResource(TAB_TAGS[position]).getValue());
			}
		}).attach();

		// FBReader-Android-2: Apply SDK 36+ status-bar/cutout top+horizontal insets to container and nav-bar bottom insets to lists (T08, T21)
		final int tabInitL = myRootContainer.getPaddingLeft();
		final int tabInitT = myRootContainer.getPaddingTop();
		final int tabInitR = myRootContainer.getPaddingRight();
		final int tabInitB = myRootContainer.getPaddingBottom();
		final int thisInitB = myThisBookList.getPaddingBottom();
		final int allInitB = myAllBooksList.getPaddingBottom();
		final int searchInitB = mySearchResultsList.getPaddingBottom();
		myRootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
			final android.graphics.Insets topAndSides = insets.getInsets(
				WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()
			);
			final android.graphics.Insets bottom = insets.getInsets(
				WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()
			);
			v.setPadding(
				tabInitL + topAndSides.left,
				tabInitT + topAndSides.top,
				tabInitR + topAndSides.right,
				tabInitB
			);
			myThisBookList.setPadding(
				myThisBookList.getPaddingLeft(), myThisBookList.getPaddingTop(),
				myThisBookList.getPaddingRight(), thisInitB + bottom.bottom
			);
			myAllBooksList.setPadding(
				myAllBooksList.getPaddingLeft(), myAllBooksList.getPaddingTop(),
				myAllBooksList.getPaddingRight(), allInitB + bottom.bottom
			);
			mySearchResultsList.setPadding(
				mySearchResultsList.getPaddingLeft(), mySearchResultsList.getPaddingTop(),
				mySearchResultsList.getPaddingRight(), searchInitB + bottom.bottom
			);
			return insets;
		});
		WindowInsetsUtil.requestApplyInsetsWhenAttached(myRootContainer);

		myViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
			@Override
			public void onPageSelected(int position) {
				if (position == 2 && mySearchResultsAdapter == null) {
					onSearchRequested();
				}
			}
		});

		myBook = FBReaderIntents.getBookExtra(getIntent(), myCollection);
		if (myBook == null) {
			finish();
		}
		myBookmark = FBReaderIntents.getBookmarkExtra(getIntent());
	}

	@Override
	protected void onStart() {
		super.onStart();

		myCollection.bindToService(this, new Runnable() {
			public void run() {
				if (myAllBooksAdapter != null) {
					return;
				}

				myThisBookAdapter = new BookmarksAdapter(myThisBookList, myBookmark != null);
				myAllBooksAdapter = new BookmarksAdapter(myAllBooksList, false);
				myCollection.addListener(BookmarksActivity.this);

				updateStyles();
				loadBookmarks();
			}
		});

		OrientationUtil.setOrientation(this, getIntent());
	}

	private void updateStyles() {
		synchronized (myStyles) {
			myStyles.clear();
			for (HighlightingStyle style : myCollection.highlightingStyles()) {
				myStyles.put(style.Id, style);
			}
		}
	}

	private void loadBookmarks() {
		new Thread(new Runnable() {
			public void run() {
				synchronized (myBookmarksLock) {
					if (myBook == null) {
						return;
					}
					for (BookmarkQuery query = new BookmarkQuery(myBook, 50); ; query = query.next()) {
						final List<Bookmark> thisBookBookmarks = myCollection.bookmarks(query);
						if (thisBookBookmarks.isEmpty()) {
							break;
						}
						myThisBookAdapter.addAll(thisBookBookmarks);
						myAllBooksAdapter.addAll(thisBookBookmarks);
					}
					for (BookmarkQuery query = new BookmarkQuery(50); ; query = query.next()) {
						final List<Bookmark> allBookmarks = myCollection.bookmarks(query);
						if (allBookmarks.isEmpty()) {
							break;
						}
						myAllBooksAdapter.addAll(allBookmarks);
					}
				}
			}
		}).start();
	}

	private void updateBookmarks(final Book book) {
		new Thread(new Runnable() {
			public void run() {
				synchronized (myBookmarksLock) {
					if (myBook == null || myThisBookAdapter == null || myAllBooksAdapter == null) {
						return;
					}
					final boolean flagThisBookTab = book.getId() == myBook.getId();
					final boolean flagSearchTab = mySearchResultsAdapter != null;

					final Map<String, Bookmark> oldBookmarks = new HashMap<>();
					if (flagThisBookTab) {
						for (Bookmark b : myThisBookAdapter.bookmarks()) {
							oldBookmarks.put(b.Uid, b);
						}
					} else {
						for (Bookmark b : myAllBooksAdapter.bookmarks()) {
							if (b.BookId == book.getId()) {
								oldBookmarks.put(b.Uid, b);
							}
						}
					}
					final String pattern = myBookmarkSearchPatternOption.getValue().toLowerCase();

					for (BookmarkQuery query = new BookmarkQuery(book, 50); ; query = query.next()) {
						final List<Bookmark> loaded = myCollection.bookmarks(query);
						if (loaded.isEmpty()) {
							break;
						}
						for (Bookmark b : loaded) {
							final Bookmark old = oldBookmarks.remove(b.Uid);
							myAllBooksAdapter.replace(old, b);
							if (flagThisBookTab) {
								myThisBookAdapter.replace(old, b);
							}
							if (flagSearchTab && MiscUtil.matchesIgnoreCase(b.getText(), pattern)) {
								mySearchResultsAdapter.replace(old, b);
							}
						}
					}
					myAllBooksAdapter.removeAll(oldBookmarks.values());
					if (flagThisBookTab) {
						myThisBookAdapter.removeAll(oldBookmarks.values());
					}
					if (flagSearchTab) {
						mySearchResultsAdapter.removeAll(oldBookmarks.values());
					}
				}
			}
		}).start();
	}

	@Override
	protected void onNewIntent(Intent intent) {
		super.onNewIntent(intent);
		OrientationUtil.setOrientation(this, intent);

		if (!Intent.ACTION_SEARCH.equals(intent.getAction())) {
			return;
		}
		String pattern = intent.getStringExtra(SearchManager.QUERY);
		if (pattern == null) {
			return;
		}
		myBookmarkSearchPatternOption.setValue(pattern);

		final LinkedList<Bookmark> bookmarks = new LinkedList<>();
		pattern = pattern.toLowerCase();
		if (myAllBooksAdapter != null) {
			for (Bookmark b : myAllBooksAdapter.bookmarks()) {
				if (MiscUtil.matchesIgnoreCase(b.getText(), pattern)) {
					bookmarks.add(b);
				}
			}
		}
		if (!bookmarks.isEmpty()) {
			mySearchResultsList.setVisibility(View.VISIBLE);
			if (mySearchResultsAdapter == null) {
				mySearchResultsAdapter = new BookmarksAdapter(mySearchResultsList, false);
			} else {
				mySearchResultsAdapter.clear();
			}
			mySearchResultsAdapter.addAll(bookmarks);
			myViewPager.setCurrentItem(2, false);
		} else {
			UIMessageUtil.showErrorMessage(this, "bookmarkNotFound");
		}
	}

	@Override
	protected void onDestroy() {
		myCollection.unbind();
		super.onDestroy();
	}

	@Override
	public boolean onSearchRequested() {
		startSearch(myBookmarkSearchPatternOption.getValue(), true, null, false);
		return true;
	}

	private void showBookmarkContextDialog(final Bookmark bookmark) {
		final String[] items = new String[] {
			myResource.getResource("openBook").getValue(),
			myResource.getResource("editBookmark").getValue(),
			myResource.getResource("deleteBookmark").getValue()
		};
		new AlertDialog.Builder(this)
			.setTitle(bookmark.getText())
			.setItems(items, new DialogInterface.OnClickListener() {
				@Override
				public void onClick(DialogInterface dialog, int which) {
					switch (which) {
						case 0:
							gotoBookmark(bookmark);
							break;
						case 1: {
							final Intent intent = new Intent(BookmarksActivity.this, EditBookmarkActivity.class);
							FBReaderIntents.putBookmarkExtra(intent, bookmark);
							OrientationUtil.startActivity(BookmarksActivity.this, intent);
							break;
						}
						case 2:
							myCollection.deleteBookmark(bookmark);
							break;
					}
				}
			})
			.show();
	}

	private void gotoBookmark(Bookmark bookmark) {
		bookmark.markAsAccessed();
		myCollection.saveBookmark(bookmark);
		final Book book = myCollection.getBookById(bookmark.BookId);
		if (book != null) {
			FBReader.openBookActivity(this, book, bookmark);
		} else {
			UIMessageUtil.showErrorMessage(this, "cannotOpenBook");
		}
	}

	public RecyclerView getThisBookRecyclerViewForTesting() {
		return myThisBookList;
	}

	private final class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.ViewHolder> {
		private final List<Bookmark> myBookmarksList =
			Collections.synchronizedList(new LinkedList<Bookmark>());
		private volatile boolean myShowAddBookmarkItem;

		class ViewHolder extends RecyclerView.ViewHolder {
			final ImageView imageView;
			final View colorContainer;
			final AmbilWarnaPrefWidgetView colorView;
			final TextView textView;
			final TextView bookTitleView;

			ViewHolder(@NonNull View itemView) {
				super(itemView);
				imageView = ViewUtil.findImageView(itemView, R.id.bookmark_item_icon);
				colorContainer = ViewUtil.findView(itemView, R.id.bookmark_item_color_container);
				colorView = (AmbilWarnaPrefWidgetView)ViewUtil.findView(itemView, R.id.bookmark_item_color);
				textView = ViewUtil.findTextView(itemView, R.id.bookmark_item_text);
				bookTitleView = ViewUtil.findTextView(itemView, R.id.bookmark_item_booktitle);
			}
		}

		BookmarksAdapter(RecyclerView recyclerView, boolean showAddBookmarkItem) {
			myShowAddBookmarkItem = showAddBookmarkItem;
			recyclerView.setAdapter(this);
		}

		public List<Bookmark> bookmarks() {
			synchronized (myBookmarksList) {
				return new ArrayList<>(myBookmarksList);
			}
		}

		public void addAll(final List<Bookmark> bookmarks) {
			runOnUiThread(new Runnable() {
				public void run() {
					synchronized (myBookmarksList) {
						for (Bookmark b : bookmarks) {
							final int position = Collections.binarySearch(myBookmarksList, b, myComparator);
							if (position < 0) {
								myBookmarksList.add(-position - 1, b);
							}
						}
					}
					notifyDataSetChanged();
				}
			});
		}

		private boolean areEqualsForView(Bookmark b0, Bookmark b1) {
			return b0.getStyleId() == b1.getStyleId()
				&& b0.getText().equals(b1.getText())
				&& b0.getTimestamp(Bookmark.DateType.Latest).equals(b1.getTimestamp(Bookmark.DateType.Latest));
		}

		public void replace(final Bookmark old, final Bookmark b) {
			if (old != null && areEqualsForView(old, b)) {
				return;
			}
			runOnUiThread(new Runnable() {
				public void run() {
					synchronized (myBookmarksList) {
						if (old != null) {
							myBookmarksList.remove(old);
						}
						final int position = Collections.binarySearch(myBookmarksList, b, myComparator);
						if (position < 0) {
							myBookmarksList.add(-position - 1, b);
						}
					}
					notifyDataSetChanged();
				}
			});
		}

		public void removeAll(final Collection<Bookmark> bookmarks) {
			if (bookmarks.isEmpty()) {
				return;
			}
			runOnUiThread(new Runnable() {
				public void run() {
					myBookmarksList.removeAll(bookmarks);
					notifyDataSetChanged();
				}
			});
		}

		public void clear() {
			runOnUiThread(new Runnable() {
				public void run() {
					myBookmarksList.clear();
					notifyDataSetChanged();
				}
			});
		}

		public Bookmark getItem(int position) {
			if (myShowAddBookmarkItem) {
				--position;
			}
			return position >= 0 ? myBookmarksList.get(position) : null;
		}

		@Override
		public int getItemCount() {
			return myShowAddBookmarkItem ? myBookmarksList.size() + 1 : myBookmarksList.size();
		}

		@NonNull
		@Override
		public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
			final View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.bookmark_item, parent, false);
			return new ViewHolder(view);
		}

		@Override
		public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
			final Bookmark bookmark = getItem(position);
			if (bookmark == null) {
				holder.imageView.setVisibility(View.VISIBLE);
				holder.imageView.setImageResource(R.drawable.ic_list_plus);
				holder.colorContainer.setVisibility(View.GONE);
				holder.textView.setText(myResource.getResource("new").getValue());
				holder.bookTitleView.setVisibility(View.GONE);
			} else {
				holder.imageView.setVisibility(View.GONE);
				holder.colorContainer.setVisibility(View.VISIBLE);
				BookmarksUtil.setupColorView(holder.colorView, myStyles.get(bookmark.getStyleId()));
				holder.textView.setText(bookmark.getText());
				if (myShowAddBookmarkItem) {
					holder.bookTitleView.setVisibility(View.GONE);
				} else {
					holder.bookTitleView.setVisibility(View.VISIBLE);
					holder.bookTitleView.setText(bookmark.BookTitle);
				}
			}

			holder.itemView.setOnClickListener(new View.OnClickListener() {
				@Override
				public void onClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos == RecyclerView.NO_POSITION) {
						return;
					}
					final Bookmark item = getItem(pos);
					if (item != null) {
						gotoBookmark(item);
					} else if (myShowAddBookmarkItem) {
						myShowAddBookmarkItem = false;
						myCollection.saveBookmark(myBookmark);
					}
				}
			});
			holder.itemView.setOnLongClickListener(new View.OnLongClickListener() {
				@Override
				public boolean onLongClick(View v) {
					final int pos = holder.getBindingAdapterPosition();
					if (pos == RecyclerView.NO_POSITION) {
						return false;
					}
					final Bookmark item = getItem(pos);
					if (item != null) {
						showBookmarkContextDialog(item);
						return true;
					}
					return false;
				}
			});
		}
	}

	@Override
	public void onBookEvent(BookEvent event, Book book) {
		switch (event) {
			default:
				break;
			case BookmarkStyleChanged:
				runOnUiThread(new Runnable() {
					public void run() {
						updateStyles();
						if (myAllBooksAdapter != null) {
							myAllBooksAdapter.notifyDataSetChanged();
						}
						if (myThisBookAdapter != null) {
							myThisBookAdapter.notifyDataSetChanged();
						}
						if (mySearchResultsAdapter != null) {
							mySearchResultsAdapter.notifyDataSetChanged();
						}
					}
				});
				break;
			case BookmarksUpdated:
				updateBookmarks(book);
				break;
		}
	}

	@Override
	public void onBuildEvent(IBookCollection.Status status) {
	}
}
