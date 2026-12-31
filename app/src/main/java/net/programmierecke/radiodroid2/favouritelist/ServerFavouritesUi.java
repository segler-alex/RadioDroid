package net.programmierecke.radiodroid2.favouritelist;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

import net.programmierecke.radiodroid2.R;
import net.programmierecke.radiodroid2.RadioDroidApp;

/** What the screens of the app show for the favourite list of the servers. */
public final class ServerFavouritesUi {
    private static AlertDialog question;
    private static ServerFavourites.Report asked;

    private ServerFavouritesUi() {
    }

    /**
     * Asks which favourites shall stay, the ones of the phone or the ones of the servers.
     * Only one question is open at a time.
     *
     * @param context  of the activity that is in front
     * @param callback gets what the decision led to. Nothing when the question is closed without one.
     */
    public static void askConflict(Context context, final RadioDroidApp app, final ServerFavourites.Report report,
                                   final ServerFavourites.Callback callback) {
        if (question != null) {
            return;
        }
        asked = report;
        question = new AlertDialog.Builder(context)
                .setTitle(R.string.favourite_list_conflict_title)
                .setMessage(context.getString(R.string.favourite_list_conflict, app.getFavouriteManager().size(), report.serverCount))
                .setPositiveButton(R.string.favourite_list_keep_phone, (dialog, which) -> {
                    asked = null;
                    ServerFavourites.resolve(app, report, false, callback);
                })
                .setNegativeButton(R.string.favourite_list_keep_server, (dialog, which) -> {
                    asked = null;
                    ServerFavourites.resolve(app, report, true, callback);
                })
                .setNeutralButton(R.string.action_cancel, (dialog, which) -> asked = null)
                .setOnCancelListener(dialog -> asked = null)
                .setOnDismissListener(dialog -> question = null)
                .show();
    }

    /**
     * The activity leaves the front. A question that is still open is closed and asked again
     * when the main screen is in front the next time.
     */
    public static void onPause() {
        if (question != null) {
            AlertDialog open = question;
            question = null;
            if (asked != null) {
                ServerFavourites.askAgain(asked);
                asked = null;
            }
            open.setOnDismissListener(null);
            open.dismiss();
        }
    }

    /** The text that tells what an exchange did. Not for a conflict. */
    public static int message(ServerFavourites.Report report) {
        if (report.changedMeanwhile) {
            return R.string.favourite_list_changed_meanwhile;
        }
        if (report.error != null) {
            return message(report.error);
        }
        switch (report.outcome) {
            case UPLOADED:
                return R.string.favourite_list_uploaded;
            case DOWNLOADED:
                return R.string.favourite_list_downloaded;
            case ENDED:
                return R.string.favourite_list_ended;
            default:
                return R.string.favourite_list_unchanged;
        }
    }

    /** The text that tells why something did not work. */
    public static int message(FavouriteListException error) {
        switch (error.reason) {
            case NOT_AVAILABLE:
                return R.string.favourite_list_error_not_available;
            case TOO_LARGE:
                return R.string.favourite_list_error_too_large;
            case LIMIT:
                return R.string.favourite_list_error_limit;
            case FULL:
                return R.string.favourite_list_error_full;
            case REFUSED:
                return R.string.favourite_list_error_refused;
            case BUSY:
                return R.string.favourite_list_error_busy;
            case UNREADABLE:
                return R.string.favourite_list_error_unreadable;
            case NOT_FOUND:
                return R.string.favourite_list_error_not_found;
            case INVALID_LINK:
                return R.string.favourite_list_error_invalid_link;
            default:
                return R.string.favourite_list_error_unreachable;
        }
    }
}
