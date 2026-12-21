// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.google.search;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile so Ember Quick Search can be opened from anywhere, even without root. */
public final class QuickSearchTileService extends TileService {
  @Override
  public void onStartListening() {
    Tile tile = getQsTile();
    if (tile != null) {
      tile.setState(Tile.STATE_INACTIVE);
      tile.updateTile();
    }
  }

  @Override
  public void onClick() {
    Intent intent = new Intent(this, QuickSearchActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if (Build.VERSION.SDK_INT >= 34) {
      PendingIntent pi =
          PendingIntent.getActivity(
              this,
              0,
              intent,
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      startActivityAndCollapse(pi);
    } else {
      startActivityAndCollapse(intent);
    }
  }
}
