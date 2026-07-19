package net.programmierecke.radiodroid2;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class FragmentAbout extends Fragment {
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.layout_about, null);

        TextView aTextVersion = view.findViewById(R.id.about_version);
        if (aTextVersion != null) {
            String version = BuildConfig.VERSION_NAME;
            aTextVersion.setText(getString(R.string.about_version, version));
        }

        View supportLink = view.findViewById(R.id.about_support_link);
        if (supportLink != null) {
            supportLink.setOnClickListener(v -> openUrl(getString(R.string.about_support_url)));
        }

        View ossLicenses = view.findViewById(R.id.about_oss_licenses);
        if (ossLicenses != null) {
            ossLicenses.setOnClickListener(v -> {
                // Since there is no dedicated licenses screen in this fork yet, 
                // we point to the main LICENCE file on GitHub.
                openUrl("https://github.com/daniellos525/RadioDroid/blob/master/LICENCE");
            });
        }

        return view;
    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            // Silent catch if no browser available
        }
    }
}
