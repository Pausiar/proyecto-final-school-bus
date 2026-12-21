package com.example.school_bus.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.BuildConfig;
import com.example.school_bus.R;

public class About extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        TextView tvVersion = findViewById(R.id.tvAboutVersion);
        tvVersion.setText(getString(R.string.version_label, BuildConfig.VERSION_NAME));

        LinearLayout rowPrivacy = findViewById(R.id.rowAboutPrivacy);
        rowPrivacy.setOnClickListener(v -> openLegal(LegalActivity.DOC_PRIVACY));

        LinearLayout rowTerms = findViewById(R.id.rowAboutTerms);
        rowTerms.setOnClickListener(v -> openLegal(LegalActivity.DOC_TERMS));

        LinearLayout rowLicenses = findViewById(R.id.rowAboutLicenses);
        rowLicenses.setOnClickListener(v -> openLegal(LegalActivity.DOC_LICENSES));

        LinearLayout rowWeb = findViewById(R.id.rowAboutWeb);
        rowWeb.setOnClickListener(v -> {
            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.WEB_URL));
            if (browser.resolveActivity(getPackageManager()) != null) {
                startActivity(browser);
            } else {
                android.widget.Toast.makeText(this, R.string.no_browser, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openLegal(String document) {
        startActivity(new Intent(this, LegalActivity.class)
                .putExtra(LegalActivity.EXTRA_DOCUMENT, document));
    }
}
