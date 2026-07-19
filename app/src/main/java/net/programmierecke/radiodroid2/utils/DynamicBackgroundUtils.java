package net.programmierecke.radiodroid2.utils;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.renderscript.Allocation;
import android.renderscript.Element;
import android.renderscript.RenderScript;
import android.renderscript.ScriptIntrinsicBlur;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.palette.graphics.Palette;

import net.programmierecke.radiodroid2.Utils;

public class DynamicBackgroundUtils {

    public static void updateBackgroundFromBitmap(final View targetView, final ImageView backgroundImageView, @Nullable Bitmap bitmap) {
        if (bitmap == null || targetView == null) {
            setDefaultBackground(targetView);
            if (backgroundImageView != null) {
                backgroundImageView.setImageDrawable(null);
            }
            return;
        }

        if (backgroundImageView != null) {
            updateBlurredBackground(backgroundImageView, bitmap);
        }

        Palette.from(bitmap).generate(palette -> {
            if (palette == null) {
                if (backgroundImageView == null) {
                    setDefaultBackground(targetView);
                }
                return;
            }

            // Get vibrant or muted colors
            int color1 = palette.getVibrantColor(palette.getMutedColor(Color.DKGRAY));
            int color2 = palette.getDarkMutedColor(Color.BLACK);

            // Mix with surface color to ensure it's not too bright/loud
            boolean isDark = Utils.isDarkTheme(targetView.getContext());
            int surfaceColor = isDark ? Color.parseColor("#1A1C1E") : Color.parseColor("#FDFBFF");
            
            color1 = blendColors(color1, surfaceColor, 0.7f);
            color2 = blendColors(color2, surfaceColor, 0.9f);

            if (backgroundImageView == null) {
                applyGradientBackground(targetView, color1, color2);
            } else {
                // If we have a blurred image, we might just want a dark tint over it
                // instead of a full gradient background on the root view
                targetView.setBackgroundColor(Color.TRANSPARENT);
            }
        });
    }

    private static void updateBlurredBackground(ImageView imageView, Bitmap bitmap) {
        Context context = imageView.getContext();
        // Scale down for faster blurring and better effect
        int width = Math.round(bitmap.getWidth() * 0.2f);
        int height = Math.round(bitmap.getHeight() * 0.2f);
        if (width <= 0 || height <= 0) {
            imageView.setImageBitmap(bitmap);
            return;
        }
        
        Bitmap inputBitmap = Bitmap.createScaledBitmap(bitmap, width, height, false);
        Bitmap outputBitmap = Bitmap.createBitmap(inputBitmap);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            imageView.setImageBitmap(bitmap);
            imageView.setRenderEffect(RenderEffect.createBlurEffect(50f, 50f, Shader.TileMode.CLAMP));
        } else {
            RenderScript rs = RenderScript.create(context);
            ScriptIntrinsicBlur theIntrinsic = ScriptIntrinsicBlur.create(rs, Element.U8_4(rs));
            Allocation tmpIn = Allocation.createFromBitmap(rs, inputBitmap);
            Allocation tmpOut = Allocation.createFromBitmap(rs, outputBitmap);
            theIntrinsic.setRadius(25f);
            theIntrinsic.setInput(tmpIn);
            theIntrinsic.forEach(tmpOut);
            tmpOut.copyTo(outputBitmap);
            imageView.setImageBitmap(outputBitmap);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            rs.destroy();
        }
    }

    private static void setDefaultBackground(View view) {
        boolean isDark = Utils.isDarkTheme(view.getContext());
        int color = isDark ? Color.parseColor("#1A1C1E") : Color.parseColor("#FDFBFF");
        view.setBackgroundColor(color);
    }

    private static void applyGradientBackground(View view, int colorTop, int colorBottom) {
        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{colorTop, colorBottom}
        );
        gradient.setCornerRadius(0f);
        
        // Animated transition would be nice, but simple crossfade is complex with GradientDrawable
        // For now, just set it
        view.setBackground(gradient);
    }

    private static int blendColors(int color1, int color2, float ratio) {
        final float inverseRatio = 1f - ratio;
        float r = (Color.red(color1) * ratio) + (Color.red(color2) * inverseRatio);
        float g = (Color.green(color1) * ratio) + (Color.green(color2) * inverseRatio);
        float b = (Color.blue(color1) * ratio) + (Color.blue(color2) * inverseRatio);
        return Color.rgb((int) r, (int) g, (int) b);
    }
}
