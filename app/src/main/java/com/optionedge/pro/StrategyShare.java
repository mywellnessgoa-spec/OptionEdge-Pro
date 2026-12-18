package com.optionedge.pro;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

/** Read-only access to individual JSON files explicitly shared by the user. */
public final class StrategyShare extends ContentProvider {
  static void send(MainActivity activity, JSONObject packet) {
    String payload=packet.toString();
    boolean inline = payload.length()<=180000;
    new android.app.AlertDialog.Builder(activity,android.R.style.Theme_Material_Dialog_Alert)
        .setTitle("Share with AI")
        .setItems(new String[]{inline?"Share directly as text":"Share text attachment","Share JSON attachment"},(dialog,choice)->{
          try {
            Intent send=choice==0 && inline
                ? textShare(payload)
                : attachment(activity,payload,choice==0?".txt":".json");
            Intent chooser=Intent.createChooser(send,"Choose AI app");
            if(android.os.Build.VERSION.SDK_INT>=24)
              chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
                  new ComponentName[]{activity.getComponentName()});
            activity.rememberAiHandoff();
            activity.startActivity(chooser);
            android.widget.Toast.makeText(activity,
                "Submit the request in your AI app, then share or import its JSON reply.",
                android.widget.Toast.LENGTH_LONG).show();
          }catch(Exception error){activity.warn(error);}
        }).setNegativeButton("Cancel",null).show();
  }

  static Intent textShare(String payload) {
    return new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,payload);
  }

  private static Intent attachment(MainActivity activity,String payload,String extension) throws IOException {
    String name = UUID.randomUUID() + extension;
    File folder = new File(activity.getCacheDir(), "strategy-share");
    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot share strategy");
    try (FileOutputStream out = new FileOutputStream(new File(folder, name))) {
      out.write(payload.getBytes(StandardCharsets.UTF_8));
    }
    Uri uri =
        new Uri.Builder()
            .scheme("content")
            .authority(activity.getPackageName() + ".strategy")
            .appendPath(name)
            .build();
    Intent send =
        new Intent(Intent.ACTION_SEND)
            .setType(extension.equals(".txt")?"text/plain":"application/json")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    send.setClipData(ClipData.newRawUri("OptionEdge strategy", uri));
    return send;
  }

  private File file(Uri uri) {
    String name = uri.getLastPathSegment();
    if (uri.getPathSegments().size() != 1 || name == null || !name.matches("[a-f0-9-]{36}\\.(json|txt)"))
      throw new IllegalArgumentException("Unknown file");
    return new File(new File(getContext().getCacheDir(), "strategy-share"), name);
  }

  @Override
  public boolean onCreate() {
    return true;
  }

  @Override
  public String getType(Uri uri) {
    file(uri);
    return uri.getLastPathSegment().endsWith(".txt")?"text/plain":"application/json";
  }

  @Override
  public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
    return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
  }

  @Override
  public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
    File item = file(uri);
    String[] columns =
        projection == null
            ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
            : projection;
    MatrixCursor cursor = new MatrixCursor(columns);
    Object[] row = new Object[columns.length];
    for (int i = 0; i < columns.length; i++) {
      if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = "OptionEdge-strategy"+(item.getName().endsWith(".txt")?".txt":".json");
      if (OpenableColumns.SIZE.equals(columns[i])) row[i] = item.length();
    }
    cursor.addRow(row);
    return cursor;
  }

  @Override
  public Uri insert(Uri uri, ContentValues values) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int update(Uri uri, ContentValues values, String s, String[] a) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int delete(Uri uri, String s, String[] a) {
    throw new UnsupportedOperationException();
  }
}
