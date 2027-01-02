package yuku.ambilwarna;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Shader;
import android.graphics.Shader.TileMode;
import android.util.AttributeSet;
import android.view.View;

public class AmbilWarnaKotak extends View {
	private final Paint paint = new Paint();
	private Shader luar;
	private Shader cachedShader;
	private final float[] color = { 1.f, 1.f, 1.f };

	public AmbilWarnaKotak(Context context, AttributeSet attrs) {
		super(context, attrs);
	}

	public AmbilWarnaKotak(Context context, AttributeSet attrs, int defStyle) {
		super(context, attrs, defStyle);
	}

	private void rebuildShaders(int width, int height) {
		if (width <= 0 || height <= 0) {
			cachedShader = null;
			return;
		}
		if (luar == null) {
			luar = new LinearGradient(0.f, 0.f, 0.f, height, 0xffffffff, 0xff000000, TileMode.CLAMP);
		}
		final int rgb = Color.HSVToColor(color);
		final Shader dalam = new LinearGradient(0.f, 0.f, width, 0.f, 0xffffffff, rgb, TileMode.CLAMP);
		cachedShader = new ComposeShader(luar, dalam, PorterDuff.Mode.MULTIPLY);
		paint.setShader(cachedShader);
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		luar = null;
		rebuildShaders(w, h);
	}

	@Override
	protected void onDraw(Canvas canvas) {
		super.onDraw(canvas);
		if (cachedShader == null && getWidth() > 0 && getHeight() > 0) {
			rebuildShaders(getWidth(), getHeight());
		}
		if (cachedShader != null) {
			canvas.drawRect(0.f, 0.f, getWidth(), getHeight(), paint);
		}
	}

	@Override
	public boolean performClick() {
		return super.performClick();
	}

	void setHue(float hue) {
		color[0] = hue;
		rebuildShaders(getWidth(), getHeight());
		invalidate();
	}
}
