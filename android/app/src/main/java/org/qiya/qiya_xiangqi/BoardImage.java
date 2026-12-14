package org.qiya.qiya_xiangqi;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.InputStream;

final class BoardImage {
    interface Source {
        InputStream open() throws IOException;
    }

    static {
        System.loadLibrary("chess");
    }

    private BoardImage() {}

    static String read(Source source, boolean redTurn) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = source.open()) {
            BitmapFactory.decodeStream(in, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Invalid image");
        // Bound the decoded bitmap, rotation copy and RGB buffer on high-resolution cameras.
        options.inSampleSize = 1;
        long pixels = (long) options.outWidth * options.outHeight;
        while (Math.max(options.outWidth, options.outHeight) > 4096L * options.inSampleSize ||
                pixels / options.inSampleSize / options.inSampleSize > 4_500_000L) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Matrix orientation = orientation(source);
        Bitmap bitmap;
        try (InputStream in = source.open()) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) throw new IOException("Cannot decode image");
        try {
            if (!orientation.isIdentity()) {
                Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(),
                        orientation, false);
                if (rotated != bitmap) bitmap.recycle();
                bitmap = rotated;
            }
            return recognize(bitmap, redTurn);
        } finally {
            bitmap.recycle();
        }
    }

    private static Matrix orientation(Source source) {
        Matrix transform = new Matrix();
        try (InputStream in = source.open()) {
            ExifInterface metadata = new ExifInterface(in);
            if (metadata.isFlipped()) transform.setScale(-1, 1);
            transform.postRotate(metadata.getRotationDegrees());
        } catch (IOException ignored) {
            // Some decodable formats carry no EXIF metadata.
        }
        return transform;
    }

    private static native String recognize(Bitmap bitmap, boolean redTurn);
}
