package com.example.securewebview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

/**
 * MainActivity - Displays a secure WebView or offline screen based on connectivity
 * Implements security best practices for WebView configuration
 */
public class MainActivity extends AppCompatActivity {

    // The target URL is stored as a constant and never logged or displayed in UI
    // This is a security measure to prevent URL exposure
    private static final String TARGET_URL = "https://agentmanagment.github.io/";
    
    private WebView webView;
    private FrameLayout offlineContainer;
    private Button retryButton;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize views
        webView = findViewById(R.id.webview);
        offlineContainer = findViewById(R.id.offline_container);
        retryButton = findViewById(R.id.retry_button);

        // Set up retry button click listener
        retryButton.setOnClickListener(v -> checkConnectivityAndLoadUrl());

        // Set up connectivity monitoring
        setupConnectivityMonitoring();
        
        // Configure WebView with secure settings
        configureWebView();
        
        // Initial connectivity check and load URL if online
        checkConnectivityAndLoadUrl();
    }

    /**
     * Configure WebView with secure settings
     * - Disables password saving, form data, DOM storage
     * - Restricts file access
     * - Sets cache mode to no cache
     * - Configures secure WebViewClient
     */
    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        // Clear any existing cookies for privacy
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        
        // Clear cache
        webView.clearCache(true);
        webView.clearHistory();
        webView.clearFormData();
        
        // Configure WebSettings with security in mind
        WebSettings webSettings = webView.getSettings();
        
        // JavaScript is required for most modern websites
        webSettings.setJavaScriptEnabled(true);
        
        // Disable features that could store sensitive data
        webSettings.setSavePassword(false);       // Disable password saving
        webSettings.setSaveFormData(false);       // Disable form data saving
        webSettings.setDomStorageEnabled(false);  // Disable DOM storage if possible
        webSettings.setDatabaseEnabled(false);    // Disable database storage
        webSettings.setAllowFileAccess(false);    // Disable file access
        webSettings.setAllowContentAccess(false); // Disable content access
        webSettings.setAllowFileAccessFromFileURLs(false);
        webSettings.setAllowUniversalAccessFromFileURLs(false);
        
        // Set cache mode to no cache
        webSettings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        
        // Set WebViewClient to handle page navigation and errors
        webView.setWebViewClient(new SecureWebViewClient());
        
        // Set WebChromeClient for handling JavaScript dialogs and other UI elements
        webView.setWebChromeClient(new WebChromeClient());
    }

    /**
     * Set up connectivity monitoring using ConnectivityManager
     * Uses NetworkCallback for API 21+ for real-time connectivity updates
     */
    private void setupConnectivityMonitoring() {
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        
        // Create NetworkCallback to monitor connectivity changes
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                // Run on UI thread since we're updating UI
                runOnUiThread(() -> {
                    // We're online, load the URL
                    showWebView();
                    if (webView.getUrl() == null) {
                        webView.loadUrl(TARGET_URL);
                    }
                });
            }

            @Override
            public void onLost(@NonNull Network network) {
                // Run on UI thread since we're updating UI
                runOnUiThread(() -> {
                    // We're offline, show offline screen
                    showOfflineView();
                });
            }
        };
        
        // Register the callback for all network types
        NetworkRequest networkRequest = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        connectivityManager.registerNetworkCallback(networkRequest, networkCallback);
    }

    /**
     * Check if device is connected to the internet and load URL if online
     */
    private void checkConnectivityAndLoadUrl() {
        if (isConnected()) {
            showWebView();
            webView.loadUrl(TARGET_URL);
        } else {
            showOfflineView();
        }
    }

    /**
     * Check if the device has an active internet connection
     * @return true if connected, false otherwise
     */
    private boolean isConnected() {
        if (connectivityManager == null) {
            return false;
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // For API 23+
            Network network = connectivityManager.getActiveNetwork();
            if (network == null) {
                return false;
            }
            
            NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
            return capabilities != null && 
                   capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                   capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } else {
            // For API 21-22
            @SuppressWarnings("deprecation")
            android.net.NetworkInfo activeNetworkInfo = connectivityManager.getActiveNetworkInfo();
            return activeNetworkInfo != null && activeNetworkInfo.isConnected();
        }
    }

    /**
     * Show the WebView and hide the offline view
     */
    private void showWebView() {
        webView.setVisibility(View.VISIBLE);
        offlineContainer.setVisibility(View.GONE);
    }

    /**
     * Show the offline view and hide the WebView
     */
    private void showOfflineView() {
        webView.setVisibility(View.GONE);
        offlineContainer.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        // Unregister network callback to prevent memory leaks
        if (connectivityManager != null && networkCallback != null) {
            connectivityManager.unregisterNetworkCallback(networkCallback);
        }
        
        // Clear cookies and cache when app is closed
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        webView.clearCache(true);
        
        super.onDestroy();
    }

    /**
     * Custom WebViewClient that implements security features:
     * - Blocks navigation to non-HTTPS URLs
     * - Prevents opening external browsers
     * - Shows offline screen on errors
     */
    private class SecureWebViewClient extends WebViewClient {
        
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            
            // Only allow HTTPS URLs from the same domain
            if (url.startsWith("https://") && url.contains("agentmanagment.github.io")) {
                return false; // Let WebView handle the URL
            }
            
            // Block all other URLs
            return true; // Don't load the URL
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            // Show offline screen on errors
            if (request.isForMainFrame()) {
                showOfflineView();
            }
        }
    }

    @Override
    public void onBackPressed() {
        // Handle back button press to navigate back in WebView history if possible
        if (webView.canGoBack() && webView.getVisibility() == View.VISIBLE) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}