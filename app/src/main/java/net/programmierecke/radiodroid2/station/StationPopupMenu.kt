package net.programmierecke.radiodroid2.station

import android.content.Context
import android.view.View
import android.widget.ImageView
import android.widget.PopupMenu
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.players.PlayStationTask
import net.programmierecke.radiodroid2.players.selector.PlayerType
import net.programmierecke.radiodroid2.service.PlayerServiceUtil

object StationPopupMenu {
    fun open(view: View, context: Context, activity: FragmentActivity, station: DataRadioStation): PopupMenu {
        val rootView = view.rootView
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(activity.applicationContext)
        val playExternal = sharedPref.getBoolean("play_external", false)
        
        val popupMenu = PopupMenu(context, view)
        popupMenu.inflate(R.menu.station_popup_menu)
        
        // Adjust menu items based on preferences
        val menu = popupMenu.menu
        menu.findItem(R.id.menu_play_in_radiodroid).isVisible = playExternal
        menu.findItem(R.id.menu_play_in_external_player).isVisible = !playExternal
        
        // Set up click listeners
        popupMenu.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.menu_play_in_radiodroid -> {
                    StationActions.playInRadioDroid(context, station)
                    true
                }
                R.id.menu_play_in_external_player -> {
                    Utils.playAndWarnIfMetered(
                        context.applicationContext as RadioDroidApp,
                        station,
                        PlayerType.EXTERNAL,
                    ) {
                        CoroutineScope(Dispatchers.IO).launch {
                            @Suppress("DEPRECATION")
                            PlayStationTask.playExternal(station, context).execute()
                        }
                    }
                    true
                }
                R.id.menu_visit_homepage -> {
                    StationActions.openStationHomeUrl(activity, station)
                    true
                }
                R.id.menu_share -> {
                    StationActions.share(context, station)
                    true
                }
                R.id.menu_add_alarm -> {
                    StationActions.setAsAlarm(activity, station)
                    true
                }
                R.id.menu_refresh_icon -> {
                    // Refreshing icon requires an ImageView, looking it up from the view
                    val imageView: ImageView? = view.findViewById(R.id.imageViewIcon)
                        ?: view.findViewById(R.id.iconImageViewIcon)
                    if (imageView != null) {
                        PlayerServiceUtil.forceRefreshStationIcon(station, imageView)
                    } else {
                        // Without ImageView, just clear the cache; it will reload automatically next time
                        net.programmierecke.radiodroid2.service.StationIconCache
                            .getInstance(context).removeIcon(station.StationUuid)
                    }
                    true
                }
                R.id.menu_delete -> {
                    StationActions.removeFromFavourites(context, rootView, rootView, station)
                    true
                }
                else -> false
            }
        }
        
        popupMenu.show()
        return popupMenu
    }
}