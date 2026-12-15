// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import java.io.File;

/** A user-picked local copy of a document, free of Android Uri types for feature boundaries. */
public final class PickedFile {
  public final String displayName;
  public final File file;

  public PickedFile(String displayName, File file) {
    this.displayName = displayName;
    this.file = file;
  }
}
