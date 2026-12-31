package io.github.greenjoshi.spieleinfach.ui;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.github.greenjoshi.spieleinfach.R;
import io.github.greenjoshi.spieleinfach.data.repository.DuplicateRepository;
import io.github.greenjoshi.spieleinfach.data.repository.LoanRepository;
import io.github.greenjoshi.spieleinfach.data.update.UpdateRepository;
import io.github.greenjoshi.spieleinfach.data.sync.SyncScheduler;
import io.github.greenjoshi.spieleinfach.databinding.ActivityMainBinding;
import io.github.greenjoshi.spieleinfach.domain.Game;

@AndroidEntryPoint
public class MainActivity extends AppCompatActivity {
    @Inject LoanRepository loans;
    @Inject UpdateRepository updates;
    @Inject DuplicateRepository duplicates;
    @Inject SyncScheduler sync;
    private boolean topLevel = true;
    private boolean keyboardVisible;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        loans.planReminders();
        ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            updateNavigation(binding);
            return WindowInsetsCompat.CONSUMED;
        });

        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host);
        NavController navController = host.getNavController();
        NavigationUI.setupWithNavController(binding.toolbar, navController,
                new AppBarConfiguration.Builder(binding.navigation.getMenu()).build());
        NavigationUI.setupWithNavController(binding.navigation, navController);
        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            topLevel = binding.navigation.getMenu().findItem(destination.getId()) != null;
            updateNavigation(binding);
            updateNotice(binding);
            binding.toolbar.invalidateMenu();
        });
        binding.toolbar.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
                if (topLevel) {
                    inflater.inflate(R.menu.main, menu);
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() != R.id.settingsFragment) {
                    return false;
                }
                // Bewusst ohne NavigationUI: "Zurück" soll zur Seite führen, von der man kam.
                navController.navigate(R.id.settingsFragment);
                return true;
            }
        });
        binding.noticeShow.setOnClickListener(v -> navController.navigate(
                hasUpdateNotice() ? R.id.settingsFragment : R.id.duplicatesFragment));
        binding.noticeClose.setOnClickListener(v -> {
            if (hasUpdateNotice()) {
                updates.closeNotice();
            } else {
                duplicates.closeNotice();
            }
        });
        updates.isNoticeClosed().observe(this, closed -> updateNotice(binding));
        duplicates.isNoticeClosed().observe(this, closed -> updateNotice(binding));
        duplicates.getDuplicates().observe(this, groups -> updateNotice(binding));
        updates.getAvailable().observe(this, update -> {
            updateNotice(binding);
            if (update == null) {
                updates.deleteDownload();
            }
        });
    }

    private boolean hasUpdateNotice() {
        return updates.getAvailable().getValue() != null && !updates.isNoticeClosed().getValue();
    }

    /** Bleibt auf den Hauptseiten stehen, bis er geschlossen oder erledigt ist. Eine neue Version geht vor. */
    private void updateNotice(ActivityMainBinding binding) {
        List<List<Game>> groups = duplicates.getDuplicates().getValue();
        String text = null;
        if (hasUpdateNotice()) {
            text = getString(R.string.update_available, updates.getAvailable().getValue().versionName());
        } else if (groups != null && !groups.isEmpty() && !duplicates.isNoticeClosed().getValue()) {
            text = getResources().getQuantityString(R.plurals.duplicates_notice, groups.size(), groups.size());
        }
        binding.noticeText.setText(text);
        binding.notice.setVisibility(topLevel && text != null ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        sync.appOpened();
        updates.checkDaily();
    }

    /** Die untere Leiste gibt es nur auf den Hauptseiten, und nie über der Tastatur. */
    private void updateNavigation(ActivityMainBinding binding) {
        binding.navigation.setVisibility(topLevel && !keyboardVisible ? View.VISIBLE : View.GONE);
    }
}
