package com.example.school_bus.activities;

import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.BuildConfig;
import com.example.school_bus.R;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Muestra los textos legales empaquetados en la app (sin conexión y sin rastreo).
 */
public class LegalActivity extends AppCompatActivity {

    public static final String EXTRA_DOCUMENT = "documento";
    public static final String DOC_PRIVACY = "privacidad";
    public static final String DOC_TERMS = "terminos";
    public static final String DOC_LICENSES = "licencias";

    private static final String ASSET_FOLDER = "legal/";

    private WebView webView;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_legal);

        String document = getIntent().getStringExtra(EXTRA_DOCUMENT);
        if (!DOC_PRIVACY.equals(document) && !DOC_TERMS.equals(document) && !DOC_LICENSES.equals(document)) {
            document = DOC_PRIVACY;
        }

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        setTitle(titleFor(document));

        webView = findViewById(R.id.webView);
        progressBar = findViewById(R.id.progressBar);
        webView.setWebViewClient(new WebViewClient());
        webView.getSettings().setJavaScriptEnabled(false);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);

        String html = readAsset(ASSET_FOLDER + document + ".html");
        if (html == null) {
            webView.setVisibility(View.GONE);
            progressBar.setVisibility(View.GONE);
            android.widget.Toast.makeText(this, "No se pudo abrir el documento", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }

        html = html.replace("{{WEB_URL}}", BuildConfig.WEB_URL);
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        progressBar.setVisibility(View.GONE);
    }

    private String titleFor(String document) {
        switch (document) {
            case DOC_TERMS:
                return "Términos de uso";
            case DOC_LICENSES:
                return "Licencias y créditos";
            default:
                return "Privacidad";
        }
    }

    private String readAsset(String path) {
        try (InputStream input = getAssets().open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toString("UTF-8");
        } catch (IOException e) {
            android.util.Log.e("LegalActivity", "No se pudo leer " + path, e);
            return null;
        }
    }
}
