package com.joshuaglenlee.soundrecorder2.activities;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.joshuaglenlee.soundrecorder2.R;
import com.joshuaglenlee.soundrecorder2.fragments.FileViewerFragment;
import com.joshuaglenlee.soundrecorder2.fragments.LicensesFragment;
import com.joshuaglenlee.soundrecorder2.fragments.RecordFragment;

/**
 * Main tabbed activity hosting the recorder and saved recordings list.
 */
public class MainActivity extends AppCompatActivity {
    private TabLayoutMediator mTabLayoutMediator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        AppBarLayout appBarLayout = findViewById(R.id.app_bar_layout);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        TabLayout tabs = findViewById(R.id.tabs);
        ViewPager2 pager = findViewById(R.id.pager);
        pager.setAdapter(new RecorderPagerAdapter(this));

        String[] tabTitles = {
                getString(R.string.tab_title_record),
                getString(R.string.tab_title_saved_recordings)
        };
        mTabLayoutMediator = new TabLayoutMediator(
                tabs, pager, (tab, position) -> tab.setText(tabTitles[position]));
        mTabLayoutMediator.attach();

        final int insetMask = WindowInsetsCompat.Type.systemBars()
                | WindowInsetsCompat.Type.displayCutout();

        ViewCompat.setOnApplyWindowInsetsListener(appBarLayout, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(insetMask);
            view.setPadding(insets.left, insets.top, insets.right, 0);
            return windowInsets;
        });

        ViewCompat.setOnApplyWindowInsetsListener(pager, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(insetMask);
            view.setPadding(insets.left, 0, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onDestroy() {
        if (mTabLayoutMediator != null) {
            mTabLayoutMediator.detach();
            mTabLayoutMediator = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_licenses) {
            openLicenses();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void openLicenses() {
        LicensesFragment licensesFragment = new LicensesFragment();
        licensesFragment.show(getSupportFragmentManager(), "dialog_licenses");
    }

    private static final class RecorderPagerAdapter extends FragmentStateAdapter {
        private static final int TAB_COUNT = 2;

        RecorderPagerAdapter(@NonNull FragmentActivity fragmentActivity) {
            super(fragmentActivity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            if (position == 1) {
                return FileViewerFragment.newInstance();
            }
            return RecordFragment.newInstance();
        }

        @Override
        public int getItemCount() {
            return TAB_COUNT;
        }
    }
}
