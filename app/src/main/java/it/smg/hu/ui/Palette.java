package it.smg.hu.ui;

import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.Color;

import it.smg.hu.R;
import it.smg.hu.config.Settings;

/** Day and night colours, plus the few shapes every screen shares. */
final class Palette {
    final boolean night;
    final int ground;
    final int card;
    final int pressed;
    final int text;
    final int textSoft;
    final int blue;
    final int green;
    final int yellow;
    final int red;

    private final float density_;

    Palette(Resources resources) {
        night = Settings.instance().appearance.darkTheme();
        density_ = resources.getDisplayMetrics().density;
        ground = resources.getColor(night ? R.color.ground_night : R.color.ground_day);
        card = resources.getColor(night ? R.color.card_night : R.color.card_day);
        pressed = resources.getColor(night ? R.color.pressed_night : R.color.pressed_day);
        text = resources.getColor(night ? R.color.text_night : R.color.text_day);
        textSoft = resources.getColor(night ? R.color.text_soft_night : R.color.text_soft_day);
        blue = resources.getColor(night ? R.color.sign_blue_night : R.color.sign_blue);
        green = resources.getColor(night ? R.color.sign_green_night : R.color.sign_green);
        yellow = resources.getColor(night ? R.color.sign_yellow_night : R.color.sign_yellow);
        red = resources.getColor(night ? R.color.sign_red_night : R.color.sign_red);
    }

    /** Ink for a sign: warning yellow is the only one written in black, as on the road. */
    int ink(int sign) {
        return sign == yellow ? Color.BLACK : night ? text : Color.WHITE;
    }

    /** A road sign plate: solid colour with the inset border line. */
    Drawable sign(int color) {
        GradientDrawable border = shape(Color.TRANSPARENT, 11);
        border.setStroke(px(3), ink(color));
        LayerDrawable plate = new LayerDrawable(new Drawable[]{shape(color, 16), border});
        int inset = px(6);
        plate.setLayerInset(1, inset, inset, inset, inset);
        return plate;
    }

    Drawable button(int normal, int pressedColor) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(pressedColor, 12));
        states.addState(new int[]{android.R.attr.state_focused}, shape(pressedColor, 12));
        states.addState(new int[]{}, shape(normal, 12));
        return states;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private int px(int dp) {
        return Math.round(dp * density_);
    }
}
