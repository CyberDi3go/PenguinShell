// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.inputmethod.InputMethodManager;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Process;
import android.os.SystemClock;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.Arrays;

/** The display lives only for the lifetime of the AndroidView. */
public final class DesktopSurface extends View implements DesktopWire.Screen {
    private final Object lock=new Object();
    private final RectF target=new RectF();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final DisplaySize.Projection projection=new DisplaySize.Projection();
    private final Rect edgePixels=new Rect();
    private final RectF edgeStrip=new RectF();
    private final Runnable connected, failed;
    private final ExecutorService input=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(384), r -> new Thread(r,"desk-input"));
    private volatile DesktopWire wire;
    private volatile LocalSocket socket;
    private volatile boolean closed;
    private final DesktopWire.FrameGate frames=new DesktopWire.FrameGate();
    private final DisplaySize.Viewport viewport=new DisplaySize.Viewport();
    private boolean started;
    private volatile boolean displayed;
    private final Runnable reveal=this::revealFrame;
    private void revealFrame() {
        if (closed || wire==null || displayed || !frames.active()) return;
        displayed=true;
        if(frames.active() && !controlsOpen) requestFocus();
        resizeSoon();
        if(shareClipboard && hasWindowFocus()) shareAndroidText();
        connected.run();
        invalidate();
    }
    private volatile Bitmap image;
    private final DesktopRaster raster = new DesktopRaster();
    // Keep the previous frame until the server has painted the new desktop.
    private Bitmap pending;
    private boolean monochromeReady;
    private final Runnable publishFallback=()->{
        synchronized(lock) {
            if(frames.active() && monochromeReady && pending!=null) present();
        }
    };
    private int x,y,downX,downY;
    private final DesktopInput.Scroll scroll=new DesktopInput.Scroll();
    private final DesktopInput.Pinch pinch=new DesktopInput.Pinch();
    private float focusX, focusY;
    private float zoom=1f;
    private boolean touching, pinching, panning, trackpad;
    private int scaleMode;
    private final DesktopInput.PadMotion pad=new DesktopInput.PadMotion();
    private float padX, padY;
    private long padTapTime;
    private float lastTapX,lastTapY;
    private final int doubleTapSlop;
    private boolean controlsOpen;
    private DesktopConnection imeConnection;

    /** Compose controls overlay this View without necessarily taking its focus. */
    public void setControlsOpen(boolean open) {
        if(controlsOpen==open) return;
        controlsOpen=open;
        if(open) releaseInput();
        else if(displayed && !closed && frames.active()) requestFocus();
    }
    private int frameWidth, frameHeight;

    private final DesktopInput.FrameMeter meter=new DesktopInput.FrameMeter();
    /** Pictures per second reached lately, or 0 if nothing moved. */
    public int recentRate() { return meter.peak(System.nanoTime()); }
    private boolean askedFast;
    public void preferences(boolean relative, int mode, int speed, int screen) {
        frames.setSpeed(speed,screen);
        // Only counts while this view draws, so a still desktop lets the screen rest.
        boolean fast=speed==DesktopWire.FrameGate.SCREEN;
        if(fast!=askedFast && android.os.Build.VERSION.SDK_INT>=35) {
            askedFast=fast;
            setRequestedFrameRate(fast ? screen : View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT);
        }
        if (trackpad!=relative) {
            cancelGesture();
            trackpad=relative;
            padTapTime=0;
            x=frameWidth/2; y=frameHeight/2;
            if(relative) pointer(0,x,y);
        }
        if (mode!=scaleMode) {
            scaleMode=mode;
            fit();
        }
    }

    private float pointerSpeed=1f,pointerSize=1f;
    private boolean invertScroll,clickFeedback,animations;
    /** Touch preferences. They never reach the guest, so every change is immediate. */
    public void touch(float speed,float size,boolean invert,boolean feedback,boolean animate) {
        pointerSpeed=speed;
        invertScroll=invert;
        clickFeedback=feedback && animate;
        animations=animate;
        if(pointerSize!=size) {
            pointerSize=size;
            if(physicalMouse) refreshMouseIcon();
            invalidate();
        }
    }

    private void cancelGesture() {
        removeCallbacks(longTap);
        if(dragging) pointer(0,x,y);
        touching=scrolling=dragging=false;
        scroll.cancelTap();
        padTapTime=0;
        secondary=true;
    }
    private final float density=getResources().getDisplayMetrics().density;
    private boolean dragging,secondary,scrolling;
    private final int slop;
    public DesktopSurface(Context context,Runnable connected,Runnable failed) {
        super(context);
        this.connected=connected;
        this.failed=failed;
        ViewConfiguration config=ViewConfiguration.get(context);
        slop=config.getScaledTouchSlop();
        doubleTapSlop=config.getScaledDoubleTapSlop();
        setFocusable(true);
        setFocusableInTouchMode(true);
        setBackgroundColor(0xff0d1016);
        setContentDescription("Escritorio Xfce");
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startIfVisible();
    }
    private void startIfVisible() {
        if (!started && !closed && frames.active() && isAttachedToWindow()) {
            started=true;
            new Thread(this::stream,"Xfce-display").start();
        }
    }
    /** AndroidView stays attached on task switches. Keep its frame, connection
     * and zoom while the host is paused or the search window covers it. */
    public void setHostActive(boolean active) {
        if(!closed && frames.setActive(active)) applyVisibility();
    }
    public void setSearching(boolean searching) {
        if(closed) return;
        // The dialog IME can also move the toolbar from bottom to side.
        if(searching) viewport.pauseForSearch();
        if(frames.setSearching(searching)) applyVisibility();
    }
    private void applyVisibility() {
        if(!frames.active()) {
            pauseLayout();
            releaseInput();
            removeCallbacks(publishFallback);
            return;
        }
        startIfVisible();
        synchronized(lock) {
            if(monochromeReady && pending!=null) scheduleFallback();
        }
        if(painted && !displayed) post(reveal);
        if(displayed && !controlsOpen) requestFocus();
        resumeLayout();
        invalidate();
    }
    private void stream() {
        byte[] key=new byte[8];
        try (LocalSocket local=new LocalSocket()) {
            socket=local;
            if (closed) return;
            File dir=new File(getContext().getFilesDir(),"desk");
            if (!Files.isDirectory(dir.toPath(),LinkOption.NOFOLLOW_LINKS)) throw new IOException();
            File endpoint=new File(dir,"display.sock");
            if (Files.isSymbolicLink(endpoint.toPath())) throw new IOException();
            local.connect(new LocalSocketAddress(endpoint.getPath(),LocalSocketAddress.Namespace.FILESYSTEM));
            if (closed) return;
            if (local.getPeerCredentials().getUid()!=Process.myUid()) throw new IOException();
            local.setSoTimeout(15000);
            Path path=new File(dir,"viewer-key").toPath();
            if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException();
            FileDescriptor descriptor=android.system.Os.open(path.toString(),
                android.system.OsConstants.O_RDONLY | android.system.OsConstants.O_NOFOLLOW |
                android.system.OsConstants.O_NONBLOCK | android.system.OsConstants.O_CLOEXEC, 0);
            try (DataInputStream k=new DataInputStream(new FileInputStream(descriptor))) {
                if(!android.system.OsConstants.S_ISREG(android.system.Os.fstat(descriptor).st_mode)) throw new IOException();
                k.readFully(key);
                if (k.read()!=-1) throw new IOException();
            } finally { if(descriptor.valid()) android.system.Os.close(descriptor); }
            DesktopWire client=new DesktopWire(local.getInputStream(),local.getOutputStream(),this,frames);
            client.setClipboard(clipboard);
            client.open(key);
            // Keep the startup timeout until the first frame with pixels.
            // An initial geometry notification alone cannot be displayed.
            while(!closed) {
                client.frame();
                synchronized(lock) {
                    if(painted || monochromeReady) break;
                }
            }
            if(closed) return;
            local.setSoTimeout(0);
            wire=client;
            if (painted) post(reveal);
            while(!closed) client.frame();
        } catch(Exception e) {
            if (!closed) post(()->{ if (!closed) failed.run(); });
        } finally {
            Arrays.fill(key,(byte)0);
            wire=null;
            socket=null;
        }
    }
    /** Text only moves when the user presses a button, or on every copy if
     * they turned on sharing. Android itself announces each foreign read. */
    private static final String CLIP_LABEL="Xfce";
    private static final long COPY_WAIT_MS=700;
    private boolean shareClipboard, copyPending;
    private Runnable copied;
    private final android.content.ClipboardManager.OnPrimaryClipChangedListener androidClip=()->{
        if(shareClipboard && frames.active()) shareAndroidText();
    };
    // An unanswered request must not capture whatever is copied much later.
    private final Runnable copyExpired=()->{ copyPending=false; };
    private final Runnable copyTimeout=()->{
        // Nothing new was selected. Fall back to the last text copied in Xfce.
        if(!copyPending) return;
        send(DesktopWire::requestText);
        postDelayed(this.copyExpired,COPY_WAIT_MS);
    };
    private final DesktopWire.Clipboard.Listener clipboard=new DesktopWire.Clipboard.Listener() {
        @Override public void available() {
            post(()->{
                if(closed || !(copyPending || (shareClipboard && frames.active()))) return;
                removeCallbacks(copyTimeout);
                send(DesktopWire::requestText);
            });
        }
        @Override public void received(String text) {
            post(()->{
                boolean asked=copyPending;
                copyPending=false;
                removeCallbacks(copyExpired);
                if(closed || text.isEmpty()) return;
                try {
                    clips().setPrimaryClip(android.content.ClipData.newPlainText(CLIP_LABEL,text));
                } catch(RuntimeException rejected) { return; } // Too large, or refused by a work policy.
                if(asked && copied!=null) copied.run();
            });
        }
    };
    private android.content.ClipboardManager clips() {
        return getContext().getSystemService(android.content.ClipboardManager.class);
    }
    private String androidText() {
        try {
            android.content.ClipData clip=clips().getPrimaryClip();
            if(clip==null || clip.getItemCount()==0) return "";
            CharSequence text=clip.getItemAt(0).coerceToText(getContext());
            return text==null ? "" : text.toString();
        } catch(RuntimeException refused) { return ""; }
    }
    private static boolean fromXfce(android.content.ClipDescription d) {
        return d.getLabel()!=null && CLIP_LABEL.contentEquals(d.getLabel());
    }
    /** Automatic mode. Android's text is only read once a program pastes it. */
    private void shareAndroidText() {
        android.content.ClipDescription d=clips().getPrimaryClipDescription();
        if(d==null || fromXfce(d)) return; // Never bounce the guest's own text.
        android.os.PersistableBundle extras=d.getExtras();
        // Password managers mark what they copy. Withdraw any earlier offer too,
        // or a program in Xfce could still ask for the new contents.
        boolean secret=extras!=null && extras.getBoolean("android.content.extra.IS_SENSITIVE",false);
        if(secret || !d.hasMimeType("text/*")) send(c->c.offer(null));
        else send(c->c.offer(this::androidText));
    }
    public void setClipboardSharing(boolean share) {
        if(shareClipboard==share) return;
        shareClipboard=share;
        if(share) {
            clips().addPrimaryClipChangedListener(androidClip);
            if(displayed && frames.active() && hasWindowFocus()) shareAndroidText();
        } else {
            clips().removePrimaryClipChangedListener(androidClip);
            if(!closed) send(c->c.offer(null));
        }
    }
    /** Paste with Shift+Insert, which editors, browsers and terminals all accept. */
    public boolean pasteFromAndroid() {
        if(wire==null) return true; // Still connecting. Nothing to report.
        android.content.ClipDescription d=clips().getPrimaryClipDescription();
        if(d==null || !d.hasMimeType("text/*")) return false;
        if(!fromXfce(d)) {
            // Only what was there when the button was pressed. Anything copied
            // later in Android stays out of reach until the next press.
            String text=androidText();
            if(text.isEmpty()) return false;
            send(c->c.offer(()->text));
        }
        chord(0xffe1,0,0xff63);
        return true;
    }
    /** Copy the selection with Ctrl+Insert. Ctrl+C would stop a command in a terminal. */
    public void copyToAndroid(Runnable done) {
        if(wire==null) return;
        copied=done;
        copyPending=true;
        chord(0xffe3,0,0xff63);
        removeCallbacks(copyTimeout);
        removeCallbacks(copyExpired);
        postDelayed(copyTimeout,COPY_WAIT_MS);
    }

    private void disconnect() {
        LocalSocket s=socket;
        if(s!=null) {
            try { s.shutdownInput(); } catch(Exception ignored) {}
            try { s.shutdownOutput(); } catch(Exception ignored) {}
        }
    }
    public void release() {
        if (closed) return;
        closed=true;
        frames.close();
        imeConnection=null;
        removeCallbacks(longTap);
        removeCallbacks(reveal);
        removeCallbacks(resize);
        removeCallbacks(updatePanel);
        removeCallbacks(expirePreview);
        removeCallbacks(publishFallback);
        removeCallbacks(copyTimeout);
        removeCallbacks(copyExpired);
        setClipboardSharing(false);
        stopFling();
        stopGlide();
        panelControl=null;
        resized=null;
        clearLens();
        input.shutdownNow();
        disconnect();
        quietly(relativeSocket);
    }
    @Override public void start(int w,int h) {
        Bitmap next=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);
        // Only the stream thread owns the raster. Publishing pending as image
        // later changes its visibility, never the bitmap the raster targets.
        raster.bind(next);
        synchronized(lock) {
            pending=next;
            monochromeReady=false;
        }
        removeCallbacks(publishFallback);
    }
    // A fullscreen terminal can legitimately be monochrome. Start this
    // timeout only after a frame, never from an empty geometry reply.
    @Override public void monochromeFrame() {
        synchronized(lock) {
            if(pending==null || monochromeReady) return;
            monochromeReady=true;
            if(frames.active()) scheduleFallback();
        }
    }
    private void scheduleFallback() {
        removeCallbacks(publishFallback);
        postDelayed(publishFallback,displayed?900:1500);
    }
    @Override public boolean pixels565(int x, int y, int w, int h, ByteBuffer rgb) {
        if (!raster.prepare(w, h, rgb)) return false;
        synchronized (lock) {
            raster.blit(x, y);
        }
        return true;
    }
    @Override public void pixels(int x,int y,int w,int h,int[] pixels) {
        synchronized(lock) { (pending==null?image:pending).setPixels(pixels,0,w,x,y,w,h); }
    }
    private volatile boolean painted;
    @Override public boolean acceptsMonochrome() {
        synchronized(lock) { return displayed && pending==null; }
    }
    @Override public void copy(int x,int y,int w,int h,int fromX,int fromY) {
        synchronized(lock) { raster.copy(x,y,w,h,fromX,fromY); }
    }

    /** The guest sends its pointer once. Moving it here, at the refresh rate of
     * the panel, removes the round trip through X from every finger movement. */
    private static final class Pointer {
        final Bitmap image;
        final int hotX,hotY;
        Pointer(Bitmap image,int hotX,int hotY) { this.image=image; this.hotX=hotX; this.hotY=hotY; }
    }
    private volatile Pointer pointer;
    private final Paint pointerPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF pointerArea=new RectF();
    private boolean physicalMouse;
    private PointerIcon mouseIcon;
    private float mouseIconScale;
    private Pointer mouseIconSource;
    @Override public void cursor(int w,int h,int hotX,int hotY,int[] argb) {
        // createBitmap expects straight alpha. Copy the premultiplied values as they are.
        Bitmap next=null;
        int seen=0;
        if(w>0 && h>0) {
            for(int i=0;i<argb.length;i++) {
                int c=argb[i]; // The bytes of a bitmap in memory are R, G, B, A.
                seen|=c;
                argb[i]=(c&0xff00ff00) | (c&0xff)<<16 | (c>>>16)&0xff;
            }
            next=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            next.copyPixelsFromBuffer(java.nio.IntBuffer.wrap(argb));
        }
        pointer=next==null ? null : new Pointer(next,hotX,hotY);
        pointerHidden(seen>>>24==0);
        if(frames.active()) {
            postInvalidateOnAnimation();
            if(physicalMouse) post(this::refreshMouseIcon);
        }
    }
    private void refreshMouseIcon() {
        // Resolve again without waiting for the next physical movement.
        mouseIcon=null;
        setPointerIcon(null);
    }
    /** Xfce warped the pointer, e.g. to a corner with Alt+F8. Continue from there. */
    @Override public void pointerMoved(int px,int py) {
        post(()->{
            // A game that turns with the mouse puts it back in the centre all the time.
            if(closed || free() || touching || mouseButtons!=0 || frameWidth==0 || (px==x && py==y)) return;
            x=Math.max(0,Math.min(frameWidth-1,px));
            y=Math.max(0,Math.min(frameHeight-1,py));
            padX=x; padY=y;
            // Agree on the position, or X paints a second pointer by itself.
            pointer(0,x,y);
            invalidate();
        });
    }
    // While a program hides the pointer, only the distance of each movement
    // counts. It is what 3D games do to look around without ever reaching an edge.
    private volatile boolean hidden;
    private boolean drifting; // The last movement was a distance.
    /** Mice, pens and direct touches point at a place, even if a program draws its own pointer. */
    private boolean free() { return hidden && (drifting || (trackpad && !physicalMouse && penButton==0)); }
    private volatile LocalSocket relativeSocket;
    private RelativePointer relative; // Like the wire, only for the input thread.
    private boolean relativeFailed;
    private void pointerHidden(boolean now) {
        if(hidden==now) return;
        hidden=now;
        if(now) return;
        post(()->{ if(!hidden) freeMouse(); });
        send(c->{
            if(relative==null) return;
            int[] at=relative.position();
            pointerMoved(at[0],at[1]);
        });
    }
    private RelativePointer relative() {
        if(relative!=null || relativeFailed || closed) return relative;
        LocalSocket local=new LocalSocket();
        try {
            File dir=new File(getContext().getFilesDir(),"desk");
            byte[] cookie=null;
            File[] runs=dir.listFiles((parent,name)->name.matches("r[.][a-zA-Z0-9]{6}"));
            if(runs!=null) for(File run:runs) {
                File key=new File(run,"Xauthority");
                if(cookie==null && Files.isRegularFile(key.toPath(),LinkOption.NOFOLLOW_LINKS))
                    try(InputStream in=new BufferedInputStream(new FileInputStream(key))) { cookie=RelativePointer.cookie(in); }
            }
            if(cookie==null) throw new IOException();
            local.connect(new LocalSocketAddress(new File(dir,DISPLAY).getPath(),LocalSocketAddress.Namespace.FILESYSTEM));
            if(local.getPeerCredentials().getUid()!=Process.myUid()) throw new IOException();
            local.setSoTimeout(3000);
            RelativePointer next=new RelativePointer(local.getInputStream(),local.getOutputStream());
            next.open(cookie);
            relativeSocket=local;
            if(closed) throw new IOException();
            relative=next;
        } catch(IOException | RuntimeException without) {
            // The pointer still goes from place to place, as in the rest of the desktop.
            relativeFailed=true;
            quietly(local);
        }
        return relative;
    }
    private static final String DISPLAY="x11/X27";
    private static void quietly(Closeable c) { try { if(c!=null) c.close(); } catch(IOException ignored) { } }
    private void closeRelative() {
        quietly(relativeSocket);
        relativeSocket=null;
        relative=null;
    }
    /** Run by the input thread. A button is always released where it was pressed. */
    private interface Step { void run(RelativePointer p) throws IOException; }
    private boolean relatively(boolean wanted,Step step) {
        RelativePointer p=wanted ? relative() : relative;
        if(p==null) return false;
        try {
            if(!wanted) {
                if(p.held()!=0) p.buttons(0);
                return false;
            }
            step.run(p);
            return true;
        } catch(IOException lost) {
            relativeFailed=true;
            closeRelative();
            return false;
        }
    }
    private int wireButtons;
    private void press(DesktopWire c,boolean wanted,int mask,int px,int py) throws IOException {
        if(wanted && wireButtons!=0) {
            // Pressed before the program hid the pointer. Release it without moving anything.
            int[] at={px,py};
            relatively(true,p->{ int[] now=p.position(); at[0]=now[0]; at[1]=now[1]; });
            px=at[0]; py=at[1];
        } else if(relatively(wanted,p->p.buttons(mask))) return;
        wireButtons=mask;
        c.pointer(mask,px,py);
    }
    private float driftX,driftY;
    private Nudge nudge;
    private final class Nudge implements Command {
        int dx,dy;
        final int mask,px,py;
        Nudge(int mask,int dx,int dy) { this.mask=mask; this.dx=dx; this.dy=dy; px=x; py=y; }
        public void send(DesktopWire c) throws IOException {
            int a,b;
            synchronized(motionLock) {
                if(nudge==this) nudge=null;
                a=dx; b=dy;
            }
            if(!relatively(true,p->p.move(a,b))) c.pointer(mask,px,py);
        }
    }
    /** True when the movement needs no place on the screen. */
    private boolean nudge(int mask,float dx,float dy) {
        if(!hidden) { driftX=driftY=0; drifting=false; return false; }
        drifting=true;
        driftX+=dx; driftY+=dy;
        int stepX=(int)driftX, stepY=(int)driftY;
        driftX-=stepX; driftY-=stepY;
        if(stepX==0 && stepY==0) return true;
        // Kept only for the case that the display does not accept distances.
        x=Math.max(0,Math.min(frameWidth-1,x+stepX));
        y=Math.max(0,Math.min(frameHeight-1,y+stepY));
        padX=x; padY=y;
        synchronized(motionLock) {
            if(nudge!=null && nudge.mask==mask) { nudge.dx+=stepX; nudge.dy+=stepY; frames.boost(); return true; }
            Nudge next=new Nudge(mask,stepX,stepY);
            send(next);
            nudge=next;
        }
        return true;
    }
    // Android keeps its own arrow on the screen, and it stops at the edges. Ask for the bare
    // mouse only when the pointer stays hidden after moving: typing hides it as well.
    private long hiddenMove;
    private static final long CAPTURE_MS=250;
    private void watchMouse() {
        if(!hidden) { hiddenMove=0; return; }
        long now=SystemClock.uptimeMillis();
        if(hiddenMove==0) hiddenMove=now;
        else if(now-hiddenMove>=CAPTURE_MS && !hasPointerCapture() && hasWindowFocus()) requestPointerCapture();
    }
    private void freeMouse() {
        hiddenMove=0;
        if(hasPointerCapture()) releasePointerCapture();
    }
    @Override public boolean onCapturedPointerEvent(MotionEvent e) {
        if(!frames.active() || controlsOpen || closed || !hidden || !e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)) {
            freeMouse();
            return false;
        }
        drifting=true;
        int state=buttons(e.getButtonState());
        float dx=e.getX(),dy=e.getY();
        for(int i=0;i<e.getHistorySize();i++) { dx+=e.getHistoricalX(i); dy+=e.getHistoricalY(i); }
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_MOVE && (dx!=0 || dy!=0)) nudge(mouseButtons,dx*pointerSpeed,dy*pointerSpeed);
        if(state!=mouseButtons) { mouseButtons=state; pointer(state,x,y); }
        if(action==MotionEvent.ACTION_SCROLL) turnWheel(e,state);
        return true;
    }
    private void drawPointer(Canvas canvas) {
        Pointer p=pointer;
        if(physicalMouse || frameWidth==0) return;
        drawPulse(canvas);
        if(p==null) return;
        float scale=target.width()/frameWidth, drawn=scale*pointerSize;
        // Between two guest pixels the trackpad already knows the exact place.
        boolean exact=trackpad && touching && Math.abs(padX-x)<=1 && Math.abs(padY-y)<=1;
        float px=target.left+(exact ? padX : x)*scale-p.hotX*drawn;
        float py=target.top+(exact ? padY : y)*scale-p.hotY*drawn;
        pointerArea.set(px,py,px+p.image.getWidth()*drawn,py+p.image.getHeight()*drawn);
        canvas.drawBitmap(p.image,null,pointerArea,pointerPaint);
    }
    /** A short ring where a finger clicked. It asks for frames only while it is visible. */
    private static final int PULSE_MS=240;
    private long pulseStart;
    private int pulseX,pulseY;
    private Paint pulsePaint;
    private void pulse() {
        if(!clickFeedback) return;
        pulseX=x; pulseY=y;
        pulseStart=SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }
    private void drawPulse(Canvas canvas) {
        if(pulseStart==0) return;
        float t=(SystemClock.uptimeMillis()-pulseStart)/(float)PULSE_MS;
        if(t>=1f) { pulseStart=0; return; }
        if(pulsePaint==null) {
            pulsePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
            pulsePaint.setStyle(Paint.Style.STROKE);
        }
        float eased=1-(1-t)*(1-t), scale=target.width()/frameWidth;
        float cx=target.left+(pulseX+.5f)*scale, cy=target.top+(pulseY+.5f)*scale;
        int alpha=Math.round(200*(1-t));
        // Dark under light, so that it shows on any window.
        pulsePaint.setStrokeWidth(density*4);
        pulsePaint.setColor(alpha/3<<24);
        canvas.drawCircle(cx,cy,density*(5+17*eased),pulsePaint);
        pulsePaint.setStrokeWidth(density*2);
        pulsePaint.setColor(alpha<<24 | 0x8fe4d2);
        canvas.drawCircle(cx,cy,density*(5+17*eased),pulsePaint);
        postInvalidateOnAnimation();
    }
    /** Android composes the icon of a real mouse in hardware, with no added delay. */
    private PointerIcon mouseIcon() {
        Pointer p=pointer;
        if(p==null || frameWidth==0) return PointerIcon.getSystemIcon(getContext(),PointerIcon.TYPE_NULL);
        float scale=target.width()/frameWidth*pointerSize;
        if(mouseIcon!=null && mouseIconSource==p && mouseIconScale==scale) return mouseIcon;
        int w=Math.max(1,Math.min(256,Math.round(p.image.getWidth()*scale)));
        int h=Math.max(1,Math.min(256,Math.round(p.image.getHeight()*scale)));
        Bitmap scaled=Bitmap.createScaledBitmap(p.image,w,h,true);
        mouseIcon=PointerIcon.create(scaled,Math.min(w-1,p.hotX*scale),Math.min(h-1,p.hotY*scale));
        mouseIconSource=p;
        mouseIconScale=scale;
        return mouseIcon;
    }
    private void usePhysicalMouse(boolean mouse) {
        if(physicalMouse==mouse) return;
        physicalMouse=mouse;
        invalidate();
    }

    @Override public void present() {
        boolean firstFrame;
        meter.mark(System.nanoTime());
        synchronized(lock) {
            firstFrame=pending!=null;
            if(firstFrame) { image=pending; pending=null; monochromeReady=false; }
        }
        if(firstFrame) removeCallbacks(publishFallback);
        if (!painted) { painted=true; if(wire!=null) post(reveal); }
        if(frames.active()) postInvalidateOnAnimation();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        synchronized (lock) {
            if (image==null || closed) return;
            layoutDesktop();
            drawDesktop(canvas);
            if(lens!=null && canvas.isHardwareAccelerated()) {
                // Render just the pixels under the controls, on the GPU. No
                // screenshots, bitmap copies, timers or extra frame requests.
                Canvas layer=lens.beginRecording();
                try {
                    layer.translate(-lens.getLeft(),-lens.getTop());
                    drawDesktop(layer);
                } finally { lens.endRecording(); }
                canvas.drawRenderNode(lens);
            }
            drawPointer(canvas);
        }
    }
    // Both the viewer and the frosted lens sample the current mutable image.
    // Extend only the outermost row or column into the tiny 8-pixel geometry
    // rounding gaps. The actual desktop keeps one uniform, uncropped scale.
    private void drawDesktop(Canvas canvas) {
        if(projection.fills && target.left>.25f) {
            edgePixels.set(0,0,1,frameHeight);
            edgeStrip.set(0,target.top,target.left,target.bottom);
            canvas.drawBitmap(image,edgePixels,edgeStrip,paint);
            if(target.right<getWidth()) {
                edgePixels.offsetTo(frameWidth-1,0);
                edgeStrip.set(target.right,target.top,getWidth(),target.bottom);
                canvas.drawBitmap(image,edgePixels,edgeStrip,paint);
            }
        } else if(projection.fills && target.top>.25f) {
            edgePixels.set(0,0,frameWidth,1);
            edgeStrip.set(target.left,0,target.right,target.top);
            canvas.drawBitmap(image,edgePixels,edgeStrip,paint);
            if(target.bottom<getHeight()) {
                edgePixels.offsetTo(0,frameHeight-1);
                edgeStrip.set(target.left,target.bottom,target.right,getHeight());
                canvas.drawBitmap(image,edgePixels,edgeStrip,paint);
            }
        }
        canvas.drawBitmap(image,null,target,paint);
    }
    private android.graphics.RenderNode lens;
    private final int[] windowOrigin=new int[2];
    private int lensLevel;
    public void clearLens() {
        if(lens!=null) {
            lens.discardDisplayList();
            lens=null;
            invalidate();
        }
    }
    public void setLens(int x,int y,int w,int h,int level) {
        if(closed || level<1 || android.os.Build.VERSION.SDK_INT<31 || w<=0 || h<=0) {
            clearLens();
            return;
        }
        getLocationInWindow(windowOrigin);
        x-=windowOrigin[0]; y-=windowOrigin[1];
        if(lens!=null && lens.getLeft()==x && lens.getTop()==y &&
           lens.getWidth()==w && lens.getHeight()==h && lensLevel==level) return;
        lensLevel=level;
        if(lens==null) lens=new android.graphics.RenderNode("Pocket");
        lens.setPosition(x,y,x+w,y+h);
        android.graphics.Outline shape=new android.graphics.Outline();
        shape.setRoundRect(0,0,w,h,h*.5f);
        lens.setClipToBounds(true);
        lens.setOutline(shape);
        lens.setClipToOutline(true);
        float radius=density*5f*Math.min(level,3);
        lens.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(radius,radius,android.graphics.Shader.TileMode.CLAMP));
        invalidate();
    }
    private void layoutDesktop() {
        Bitmap frame=image;
        int w=frame.getWidth(),h=frame.getHeight();
        if(w!=frameWidth || h!=frameHeight) {
            x=frameWidth==0 ? w/2 : Math.max(0, Math.min(w-1, x*w/frameWidth));
            y=frameHeight==0 ? h/2 : Math.max(0, Math.min(h-1, y*h/frameHeight));
            frameWidth=w; frameHeight=h;
            clearPreview();
            if(resized!=null) post(resized);
            // Check the 48-pixel panel against the camera at the new
            // resolution and run outside the bitmap lock.
            if(panelControl!=null) {
                removeCallbacks(updatePanel);
                post(updatePanel);
            }
            if(trackpad) {
                padX=x; padY=y;
                pointer(dragging?1:mouseButtons,x,y);
            }
        }
        int vw=getWidth(),vh=getHeight();
        if(viewport.hold(vw,vh) || keyboardSlidingOver(vw,vh)) {
            vw=viewport.width();
            vh=viewport.height();
        } else if(previewHeight>0) {
            vw=previewWidth;
            vh=previewHeight;
        }
        projection.place(vw,vh,w,h,zoom);
        // A held frame can be smaller if the keyboard was already open
        // before switching apps. Never smear its edge across the newly
        // uncovered area while waiting for the real resolution.
        if(vw<getWidth() || vh<getHeight()) projection.fills=false;
        target.set(projection.left,projection.top,projection.left+projection.width,projection.top+projection.height);
    }
    private boolean inside(float px,float py) {
        return projection.fills ? px>=0 && py>=0 && px<getWidth() && py<getHeight() : target.contains(px,py);
    }
    private void followCursor() {
        if(zoom<=1f) return;
        float px=target.left+(x+.5f)*target.width()/frameWidth;
        float py=target.top+(y+.5f)*target.height()/frameHeight;
        float dx=DesktopInput.followCursor(px,getWidth(),18*density);
        float dy=DesktopInput.followCursor(py,getHeight(),18*density);
        if(dx==0 && dy==0) return;
        float oldX=target.left,oldY=target.top;
        projection.move(dx,dy,1f);
        layoutDesktop();
        if(target.left!=oldX || target.top!=oldY) postInvalidateOnAnimation();
    }
    private Runnable resized;
    /** Xfce already has its new size, e.g. after the keyboard opened. */
    public void setResized(Runnable callback) { resized=callback; }
    public interface PanelControl { void set(int left,int right); }
    private PanelControl panelControl;
    private int panelLeft=-1,panelRight=-1;
    private int requestedWidth,requestedHeight;
    private DisplayCutout camera;
    public void setPanelControl(PanelControl control) { panelControl=control; }
    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        WindowInsets result=super.onApplyWindowInsets(insets);
        // A 180° turn can swap camera sides without changing the view size.
        WindowInsets root=getRootWindowInsets();
        DisplayCutout current=(root==null ? insets : root).getDisplayCutout();
        if(!java.util.Objects.equals(camera,current)) {
            camera=current;
            resizeSoon();
        }
        return result;
    }
    private void adjustPanel(int rows) {
        if(panelControl==null || !displayed) return;
        WindowInsets insets=getRootWindowInsets();
        if(insets==null) return;
        camera=insets.getDisplayCutout();
        int left=0,right=0;
        if(camera!=null) {
            getLocationInWindow(windowOrigin);
            int w=getWidth(), h=getHeight();
            for(Rect box:camera.getBoundingRects()) {
                int l=box.left-windowOrigin[0],r=box.right-windowOrigin[0];
                int t=box.top-windowOrigin[1],b=box.bottom-windowOrigin[1];
                left=Math.max(left,DisplaySize.panelInset(w,h,rows,l,r,t,b));
                right=Math.max(right,DisplaySize.panelInset(w,h,rows,w-r,w-l,t,b));
            }
        }
        if(left==panelLeft && right==panelRight) return;
        panelLeft=left;
        panelRight=right;
        panelControl.set(left,right);
    }
    private final Runnable updatePanel=()->{
        if(!closed && frames.active() && hasWindowFocus() &&
                frameWidth==requestedWidth && frameHeight==requestedHeight &&
                viewport.width()==getWidth() && viewport.height()==getHeight())
            adjustPanel(frameHeight);
    };
    // Keep the keyboard sliding over the old image until its replacement
    // arrives. If resizing is refused, promptly fit the entire old image.
    private int previewWidth,previewHeight,keyboardWindowWidth;
    public void setKeyboardWindowWidth(int width) { keyboardWindowWidth=width; }
    private boolean keyboardSlidingOver(int w,int h) {
        // While the IME rises the side controls can reduce both dimensions.
        // Only account for the strip within this window. A rotation that
        // changes the window width must never reuse a wider canvas.
        if(w<viewport.width() && viewport.width()<=keyboardWindowWidth) w=viewport.width();
        return viewport.slidingOver(w,h);
    }
    private final Runnable expirePreview=()->{
        previewWidth=previewHeight=0;
        invalidate();
    };
    private void clearPreview() {
        if(previewHeight==0) return;
        removeCallbacks(expirePreview);
        previewWidth=previewHeight=0;
    }
    private final Runnable resize = () -> {
        int w=getWidth(),h=getHeight();
        if(closed || !frames.active() || !hasWindowFocus() || w<64 || h<64) return;
        boolean sliding=keyboardSlidingOver(w,h);
        boolean held=viewport.hold(w,h) || sliding;
        int[] size=DisplaySize.fit(w,h,density,scaleMode);
        requestedWidth=size[0];
        requestedHeight=size[1];
        if(wire!=null && sliding && (frameWidth!=size[0] || frameHeight!=size[1])) {
            previewWidth=viewport.width();
            previewHeight=viewport.height();
            postDelayed(expirePreview,350);
        }
        viewport.settle(w,h);
        if(held && previewHeight==0) invalidate();
        if(wire==null) return;
        updatePanel.run();
        int revision=frames.revision();
        send(c -> c.resize(size[0],size[1],revision));
    };
    private void pauseLayout() {
        viewport.pause();
        frames.invalidateLayout();
        removeCallbacks(resize);
    }
    private void resumeLayout() {
        if(!frames.active() || !hasWindowFocus()) return;
        viewport.resume(SystemClock.uptimeMillis());
        resizeSoon();
    }
    private void resizeSoon() {
        frames.invalidateLayout();
        removeCallbacks(resize);
        if(!closed && frames.active() && hasWindowFocus())
            postDelayed(resize,viewport.delay(SystemClock.uptimeMillis()));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        clearPreview();
        cancelGesture();
        // A layout pass is not an explicit "Fit" command. Android can replay
        // several while returning from another window, even at the same size.
        resizeSoon();
    }
    /** The whole desktop again, from wherever the magnifier was. */
    public void restoreView() {
        if(zoom==1f || !animations || image==null) fit(); else glide(1f);
    }
    /** Magnify around the pointer, or go back to the whole desktop. */
    public void magnify() {
        if(image==null || closed) return;
        if(zoom>1f) { restoreView(); return; }
        if(animations) glide(MAGNIFIED);
        else {
            scaleAround(MAGNIFIED,pointerViewX(),pointerViewY());
            invalidate();
        }
    }
    private static final float MAGNIFIED=2f;
    private float pointerViewX() { return target.left+(x+.5f)*target.width()/frameWidth; }
    private float pointerViewY() { return target.top+(y+.5f)*target.height()/frameHeight; }
    private void scaleAround(float next,float px,float py) {
        float factor=next/zoom;
        projection.move((px-target.centerX())*(1-factor),(py-target.centerY())*(1-factor),factor);
        zoom=next;
        layoutDesktop();
    }
    private float glideFrom,glideTo,glideX,glideY;
    private long glideStart;
    private boolean gliding;
    private final Runnable glideFrame=new Runnable() {
        @Override public void run() {
            if(!gliding || closed || image==null || !frames.active()) { stopGlide(); return; }
            float t=Math.min(1f,(SystemClock.uptimeMillis()-glideStart)/210f);
            float next=DesktopInput.glide(glideFrom,glideTo,t);
            scaleAround(next,glideX,glideY);
            postInvalidateOnAnimation();
            if(t<1f) postOnAnimation(this);
            else { gliding=false; if(glideTo==1f) fit(); }
        }
    };
    private void glide(float to) {
        stopGlide();
        gliding=true;
        glideFrom=zoom; glideTo=to;
        // Out of the magnifier, any fixed point ends in the same place.
        glideX=to>1f ? pointerViewX() : getWidth()/2f;
        glideY=to>1f ? pointerViewY() : getHeight()/2f;
        glideStart=SystemClock.uptimeMillis();
        postOnAnimation(glideFrame);
    }
    private void stopGlide() {
        gliding=false;
        removeCallbacks(glideFrame);
    }
    /** What Xfce shows now, for a picture the user asked for. Null before the first frame. */
    public Bitmap snapshot() {
        synchronized(lock) {
            return image==null || closed ? null : image.copy(Bitmap.Config.RGB_565,false);
        }
    }
    /** Write a saved text as if it was typed. It never adds Enter. */
    public void write(String text) {
        if(wire==null || text.length()>4096) return;
        requestFocus();
        flushComposing();
        type(text);
    }
    public void fit() {
        stopGlide();
        zoom=1f;
        projection.reset();
        resizeSoon();
        invalidate();
    }
    private void twoFinger(MotionEvent e,boolean begin) {
        float midX=(e.getX(0)+e.getX(1))/2,midY=(e.getY(0)+e.getY(1))/2;
        float distance=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));
        if (begin) {
            stopGlide();
            scroll.begin(midX,midY,trackpad && !pad.moving() && !secondary && e.getPointerCount()==2);
            pinch.begin(distance);
            focusX=midX;
            focusY=midY;
            pinching=panning=false;
            return;
        }
        if(pinch.moved(distance,slop)) pinching=true;
        if(pinching || zoom>1f) {
            if(!pinching && !panning && Math.hypot(midX-focusX,midY-focusY)<=slop) return;
            panning=true;
            scroll.cancelTap();
            float next=pinching ? pinch.scale(zoom,distance) : zoom;
            if(next==1f && zoom==1f) return;
            float dx=focusX-target.centerX(),dy=focusY-target.centerY();
            if(next==1f) projection.reset();
            else projection.move(midX-focusX+dx*(1-next/zoom),midY-focusY+dy*(1-next/zoom),next/zoom);
            zoom=next;
            focusX=midX;
            focusY=midY;
            layoutDesktop();
            postInvalidateOnAnimation();
        } else {
            int ticks=scroll.steps(midX,midY,SCROLL_STEP_DP*density,slop);
            if(ticks!=0) scrollBy(ticks,scroll.horizontal());
        }
    }
    // View and InputConnection callbacks are serialized by the main looper. Arming
    // a shortcut changes local state only. It never leaves a modifier down on X.
    private final DesktopInput.NextModifiers nextModifiers=new DesktopInput.NextModifiers();
    public void setNextModifiers(int mask,Runnable consumed) {
        nextModifiers.set(mask,consumed);
    }
    private int withoutPhysicalKeys(int mask) {
        if(mask==0) return 0;
        if(held.indexOfValue(0xffe3)>=0) mask&=~DesktopInput.CTRL;
        if(held.indexOfValue(0xffe9)>=0) mask&=~DesktopInput.ALT;
        if(held.indexOfValue(0xffe1)>=0) mask&=~DesktopInput.SHIFT;
        return mask;
    }
    public void modifiedKey(int mask,int sym) {
        flushComposing();
        int added=withoutPhysicalKeys(mask);
        send(c->c.modifiedKey(added,sym));
    }
    public void shortcut(int modifier,int sym) {
        chord(modifier,0,sym);
    }
    public void chord(int modifier,int second,int sym) {
        // Toolbar shortcuts must not release a physical modifier still held down.
        flushComposing();
        int firstKey=held.indexOfValue(modifier)<0 ? modifier : 0;
        int secondKey=held.indexOfValue(second)<0 ? second : 0;
        send(c->c.chord(firstKey,secondKey,sym));
    }
    private interface Command { void send(DesktopWire c) throws IOException; }
    private void send(Command cmd) {
        if(!(cmd instanceof Motion)) synchronized(motionLock) {
            tail=null;
            samples.reset();
        }
        if(!(cmd instanceof Nudge)) synchronized(motionLock) { nudge=null; }
        DesktopWire c=wire;
        if(c==null || closed) return;
        frames.boost();
        try {
            input.execute(()->{
                if (closed || c!=wire) return;
                try { cmd.send(c); } catch(IOException e) { disconnect(); }
            });
        } catch (RejectedExecutionException busy) { if(!closed) disconnect(); }
    }
    // Merge consecutive motion samples only. Keys, presses and releases are
    // barriers, so a busy renderer never turns a drag into a click.
    private final Object motionLock=new Object();
    private Motion tail;
    private final DesktopInput.PointerSamples samples=new DesktopInput.PointerSamples();
    private final class Motion implements Command {
        final int mask;
        int px,py;
        Motion(int mask,int px,int py) { this.mask=mask; this.px=px; this.py=py; }
        public void send(DesktopWire c) throws IOException {
            int a,b;
            synchronized(motionLock) {
                if(tail==this) tail=null;
                a=px; b=py;
            }
            c.pointer(mask,a,b);
        }
    }
    private void move(int mask) {
        drifting=false;
        if(pointer!=null && !physicalMouse) postInvalidateOnAnimation();
        synchronized(motionLock) {
            if(!samples.changed(mask,x,y)) return;
            if(tail!=null && tail.mask==mask) { tail.px=x; tail.py=y; frames.boost(); return; }
            tail=new Motion(mask,x,y);
            send(tail);
        }
    }
    private void pointer(int button,int px,int py) {
        boolean free=free();
        send(c->press(c,free,button,px,py));
    }
    private void wheel(int mask,int dx,int dy) {
        int px=x, py=y;
        boolean free=free();
        send(c->{
            if(relatively(free,p->{
                for(int i=0;i<Math.min(8,Math.abs(dy));i++) p.click(dy>0 ? 8 : 16);
                for(int i=0;i<Math.min(8,Math.abs(dx));i++) p.click(dx>0 ? 64 : 32);
            })) return;
            c.wheel(mask,px,py,dx,dy);
        });
    }
    private void scrollBy(int ticks,boolean horizontal) {
        if(invertScroll) ticks=-ticks;
        wheel(0,horizontal ? -ticks : 0,horizontal ? 0 : ticks);
    }
    private void click(int button) {
        pulse();
        int px=x, py=y;
        boolean free=free();
        send(c->{ if(!relatively(free,p->p.click(button))) c.click(button,px,py); });
    }
    private final DesktopInput.Fling fling=new DesktopInput.Fling();
    private final DesktopInput.TripleSwipe triple=new DesktopInput.TripleSwipe();
    private VelocityTracker velocity;
    private boolean flingHorizontal;
    private long flingTime;
    private final Runnable flingFrame=new Runnable() {
        @Override public void run() {
            if(closed || !frames.active() || !fling.active()) return;
            long now=SystemClock.uptimeMillis();
            int ticks=fling.advance(now-flingTime);
            flingTime=now;
            if(ticks!=0) scrollBy(ticks,flingHorizontal);
            if(fling.active()) postOnAnimation(this);
        }
    };
    private void stopFling() {
        fling.stop();
        removeCallbacks(flingFrame);
    }
    private void startFling(MotionEvent e) {
        if(velocity==null || pinching || panning || !scroll.moving()) return;
        velocity.computeCurrentVelocity(1000);
        flingHorizontal=scroll.horizontal();
        float speed=0;
        for(int i=0;i<2;i++) speed+=flingHorizontal ? velocity.getXVelocity(e.getPointerId(i)) : velocity.getYVelocity(e.getPointerId(i));
        if(!fling.start(speed/2,SCROLL_STEP_DP*density,260*density)) return;
        flingTime=SystemClock.uptimeMillis();
        postOnAnimation(flingFrame);
    }
    private static final float SCROLL_STEP_DP=24;
    private static float middle(MotionEvent e,boolean horizontal) {
        float sum=0;
        for(int i=0;i<3;i++) sum+=horizontal ? e.getX(i) : e.getY(i);
        return sum/3;
    }
    public interface DesktopGesture { void run(int direction); }
    private DesktopGesture desktopGesture;
    /** Workspaces and window list. The host decides what each direction does. */
    public void setDesktopGesture(DesktopGesture gesture) { desktopGesture=gesture; }
    private boolean threeFingers(MotionEvent e,int action) {
        if(action==MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount()==3 && !dragging && !pinching && !panning) {
            cancelGesture();
            triple.begin(middle(e,true),middle(e,false));
            return true;
        }
        if(!triple.active()) return false;
        if(action==MotionEvent.ACTION_MOVE && e.getPointerCount()==3) {
            int direction=triple.update(middle(e,true),middle(e,false),56*density);
            if(direction!=DesktopInput.TripleSwipe.NONE && desktopGesture!=null) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                desktopGesture.run(direction);
            }
        } else if(action==MotionEvent.ACTION_POINTER_UP && e.getPointerCount()==3) {
            // Same as a laptop: the middle button opens a link in a new tab
            // and pastes the selection in a terminal.
            if(trackpad && triple.tap(middle(e,true),middle(e,false),slop*1.5f) &&
                e.getEventTime()-e.getDownTime()<ViewConfiguration.getDoubleTapTimeout()) click(2);
            triple.end();
        } else if(action!=MotionEvent.ACTION_MOVE) triple.end();
        return true;
    }

    /** A pen points at the exact place in both pointer modes. It hovers,
     * its side button is the secondary click, and its eraser the middle one. */
    private static boolean stylus(MotionEvent e) {
        int tool=e.getToolType(0);
        return tool==MotionEvent.TOOL_TYPE_STYLUS || tool==MotionEvent.TOOL_TYPE_ERASER;
    }
    private int penButton;
    private boolean pen(MotionEvent e) {
        if(!frames.active() || controlsOpen || wire==null || target.isEmpty() || image==null) return false;
        int action=DesktopInput.penAction(e.getActionMasked());
        boolean ending=action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL;
        if(penButton==0 && !inside(e.getX(),e.getY())) return false;
        usePhysicalMouse(false);
        x=DesktopInput.pixel(e.getX(),target.left,target.width(),frameWidth);
        y=DesktopInput.pixel(e.getY(),target.top,target.height(),frameHeight);
        padX=x; padY=y;
        if(action==MotionEvent.ACTION_DOWN) {
            if(touching) cancelGesture();
            stopFling();
            requestFocus();
            flushComposing();
            // Raw 211 means that the pen went down with its button held.
            boolean side=e.getActionMasked()!=action ||
                (e.getButtonState()&(MotionEvent.BUTTON_STYLUS_PRIMARY|MotionEvent.BUTTON_SECONDARY))!=0;
            penButton=side ? 4 : e.getToolType(0)==MotionEvent.TOOL_TYPE_ERASER ? 2 : 1;
            pointer(0,x,y);
            pointer(penButton,x,y);
        } else if(ending) {
            if(penButton!=0) pointer(0,x,y);
            penButton=0;
        } else if(action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_HOVER_MOVE ||
                action==MotionEvent.ACTION_HOVER_ENTER) move(penButton);
        if(pointer!=null) postInvalidateOnAnimation();
        return true;
    }

    private void beginPadDrag() {
        if(!dragging && pad.dragging()) {
            dragging=true;
            pointer(1,x,y);
        }
    }
    private void movePad(MotionEvent e) {
        if(!pad.move(e.getX(),e.getY(),e.getEventTime(),density,zoom,slop)) return;
        removeCallbacks(longTap);
        beginPadDrag();
        if(nudge(dragging?1:0,pad.deltaX*pointerSpeed,pad.deltaY*pointerSpeed)) return;
        padX=Math.max(0,Math.min(frameWidth-1,padX+pad.deltaX*pointerSpeed));
        padY=Math.max(0,Math.min(frameHeight-1,padY+pad.deltaY*pointerSpeed));
        x=Math.round(padX); y=Math.round(padY);
        followCursor();
        move(dragging?1:0);
    }
    private final Runnable longTap=()->{
        if(touching && !dragging && !secondary && !scrolling && !pad.moving()) {
            if(trackpad) {
                pad.hold(SystemClock.uptimeMillis());
                beginPadDrag();
            } else {
                secondary=true;
                click(4);
            }
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    };
    @Override public boolean performClick() {
        super.performClick();
        click(1);
        return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int action=e.getActionMasked();
        if (!frames.active() || controlsOpen || wire==null || target.isEmpty()) return false;
        if(stylus(e)) return pen(e);
        if(e.isFromSource(InputDevice.SOURCE_MOUSE)) return mouse(e);
        // A palm resting beside the pen must not click or move anything.
        if(penButton!=0) return true;
        usePhysicalMouse(false);
        if(action==MotionEvent.ACTION_DOWN) {
            freeMouse();
            stopFling();
            triple.end();
            if(velocity==null) velocity=VelocityTracker.obtain(); else velocity.clear();
        }
        if(velocity!=null) velocity.addMovement(e);
        if(threeFingers(e,action)) return true;
        // The remaining fingers of a cancelled gesture must never turn into
        // a new pinch, click or drag after a focus change or palm contact.
        if(action!=MotionEvent.ACTION_DOWN && !touching) return true;
        if(action==MotionEvent.ACTION_CANCEL || e.getPointerCount()>2) {
            cancelGesture();
            return true;
        }
        // Anchor a direct two-finger scroll to the first point, even when it moves.
        if (!trackpad && (action==MotionEvent.ACTION_DOWN || !scrolling)) {
            if(action==MotionEvent.ACTION_DOWN && !inside(e.getX(),e.getY())) return false;
            drifting=false;
            x=DesktopInput.pixel(e.getX(),target.left,target.width(),frameWidth);
            y=DesktopInput.pixel(e.getY(),target.top,target.height(),frameHeight);
        }
        switch(action) {
            case MotionEvent.ACTION_DOWN:
                if(touching) cancelGesture();
                touching=true;
                requestFocus();
                flushComposing();
                downX=x;downY=y;
                padX=x; padY=y;
                pad.down(e.getX(),e.getY(),e.getEventTime(),trackpad &&
                    DesktopInput.startsDrag(padTapTime,e.getEventTime(),ViewConfiguration.getDoubleTapTimeout(),
                        e.getX()-lastTapX,e.getY()-lastTapY,doubleTapSlop));
                padTapTime=0;
                scrolling=dragging=secondary=false;
                pointer(0,x,y);
                if ((e.getButtonState() & MotionEvent.BUTTON_SECONDARY)!=0) {
                    secondary=true;
                    click(4);
                    break;
                }
                postDelayed(longTap,ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(longTap);
                if(dragging) pointer(0,x,y);
                dragging=false;
                if(scrolling || e.getPointerCount()!=2) {
                    scroll.cancelTap();
                    break;
                }
                scrolling=true;
                twoFinger(e,true);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if(scrolling && trackpad && e.getPointerCount()==2 && !secondary &&
                        e.getEventTime()-e.getDownTime()<ViewConfiguration.getDoubleTapTimeout() &&
                        !pinch.moved((float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1)),slop) &&
                        scroll.canTap((e.getX(0)+e.getX(1))/2,(e.getY(0)+e.getY(1))/2,slop)) {
                    click(4);
                    secondary=true;
                }
                if(scrolling && e.getPointerCount()==2) startFling(e);
                // End the gesture with the original pair. Replacing a
                // finger must not reuse their span or scroll origin.
                cancelGesture();
                break;
            case MotionEvent.ACTION_MOVE:
                if(scrolling) {
                    if (e.getPointerCount()==2) twoFinger(e,false);
                } else if(!secondary && trackpad) {
                    movePad(e);
                } else if(!secondary) {
                    if(!dragging && Math.hypot(x-downX,y-downY)*target.width()/frameWidth>slop) {
                        removeCallbacks(longTap);
                        dragging=true;
                        pointer(1,downX,downY);
                    }
                    if(dragging) move(1);
                }
                break;
            case MotionEvent.ACTION_UP:
                touching=false;
                removeCallbacks(longTap);
                if(dragging) {
                    if(trackpad) movePad(e);
                    pointer(0,x,y);
                } else if(!secondary && !scrolling && pad.tap(e.getX(),e.getY(),slop)) {
                    performClick();
                    if(trackpad) {
                        padTapTime=e.getEventTime();
                        lastTapX=e.getX(); lastTapY=e.getY();
                    }
                }
                dragging=false;
                break;
        }
        return true;
    }
    private float wheelX,wheelY;
    private int mouseButtons;
    private static int buttons(int state) {
        return ((state&MotionEvent.BUTTON_PRIMARY)!=0?1:0) |
               ((state&MotionEvent.BUTTON_TERTIARY)!=0?2:0) |
               ((state&MotionEvent.BUTTON_SECONDARY)!=0?4:0);
    }
    private boolean mouse(MotionEvent e) {
        if(!frames.active() || controlsOpen || wire==null || target.isEmpty() || image==null) return false;
        int action=e.getActionMasked();
        // Ignore the letterbox, except when finishing an existing drag.
        if(mouseButtons==0 && !inside(e.getX(),e.getY())) return false;
        usePhysicalMouse(true);
        if(action==MotionEvent.ACTION_DOWN) { requestFocus(); flushComposing(); }
        x=DesktopInput.pixel(e.getX(),target.left,target.width(),frameWidth);
        y=DesktopInput.pixel(e.getY(),target.top,target.height(),frameHeight);
        int state=buttons(e.getButtonState());
        if(action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_UP) state=0;
        if(action==MotionEvent.ACTION_DOWN && state==0) state=1;
        // Some physical touchpads send DOWN, unbuttoned MOVE, UP. A missing
        // MOVE mask must not silently release a corner that was just grabbed.
        if((action==MotionEvent.ACTION_SCROLL || action==MotionEvent.ACTION_MOVE) && state==0) state=mouseButtons;
        else mouseButtons=state;
        watchMouse();
        if(action==MotionEvent.ACTION_HOVER_MOVE || action==MotionEvent.ACTION_MOVE) move(state);
        else if(action!=MotionEvent.ACTION_SCROLL) pointer(state,x,y);
        if(action==MotionEvent.ACTION_SCROLL && !turnWheel(e,state)) move(state);
        return true;
    }
    private boolean turnWheel(MotionEvent e,int state) {
        wheelY+=e.getAxisValue(MotionEvent.AXIS_VSCROLL);
        wheelX+=e.getAxisValue(MotionEvent.AXIS_HSCROLL);
        int stepsY=(int)wheelY,stepsX=(int)wheelX;
        wheelX-=stepsX; wheelY-=stepsY;
        if(stepsX==0 && stepsY==0) return false;
        wheel(state,stepsX,stepsY);
        return true;
    }
    @Override public boolean onHoverEvent(MotionEvent e) {
        if(stylus(e)) return pen(e) || super.onHoverEvent(e);
        return (e.isFromSource(InputDevice.SOURCE_MOUSE) && mouse(e)) || super.onHoverEvent(e);
    }
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if(stylus(e)) return super.onGenericMotionEvent(e);
        if(e.isFromSource(InputDevice.SOURCE_MOUSE) || e.getActionMasked()==MotionEvent.ACTION_SCROLL)
            return mouse(e);
        return super.onGenericMotionEvent(e);
    }
    /** Game controllers. DesktopPads decides whether each event is for a game or for the pointer. */
    interface Pads {
        void release();
    }
    private Pads pads;
    void setPads(Pads next) { pads=next; }
    boolean padReady() {
        return frames.active() && !controlsOpen && !closed && wire!=null && frameWidth>0 && hasWindowFocus();
    }
    /** Longest side of the desktop, so that crossing it takes the same time at any size. */
    int padSpan() { return Math.max(frameWidth,frameHeight); }
    void padMove(float dx,float dy) {
        if(!padReady() || touching) return;
        usePhysicalMouse(false);
        if(nudge(mouseButtons,dx,dy)) return;
        // Fingers and mice keep their own position between two moves of the stick.
        if(Math.abs(padX-x)>1 || Math.abs(padY-y)>1) { padX=x; padY=y; }
        padX=Math.max(0,Math.min(frameWidth-1,padX+dx));
        padY=Math.max(0,Math.min(frameHeight-1,padY+dy));
        x=Math.round(padX); y=Math.round(padY);
        move(mouseButtons);
        followCursor();
    }
    void padButtons(int mask) {
        if(closed || mask==mouseButtons) return;
        if(mask!=0) flushComposing();
        if((mask&~mouseButtons)!=0) pulse();
        mouseButtons=mask;
        pointer(mask,x,y);
    }
    void padScroll(int ticks,boolean horizontal) { if(padReady()) scrollBy(ticks,horizontal); }
    void padKey(int sym,boolean down) {
        if(down) flushComposing();
        send(c->c.key(sym,down));
    }
    void padMenu() { if(padReady() && applicationMenu!=null) applicationMenu.run(); }
    void padKeyboard() {
        WindowInsets insets=getRootWindowInsets();
        boolean open=android.os.Build.VERSION.SDK_INT>=30 && insets!=null && insets.isVisible(WindowInsets.Type.ime());
        if(open) dismissKeyboard(); else keyboard();
    }
    @Override public PointerIcon onResolvePointerIcon(MotionEvent e,int index) {
        if(!frames.active() || controlsOpen || !inside(e.getX(index),e.getY(index)))
            return PointerIcon.getSystemIcon(getContext(),PointerIcon.TYPE_ARROW);
        // The pen already has the pointer drawn by this view.
        return stylus(e) ? PointerIcon.getSystemIcon(getContext(),PointerIcon.TYPE_NULL) : mouseIcon();
    }
    private void flushComposing() {
        if(imeConnection!=null && !imeConnection.composing.isEmpty()) imeConnection.finishComposingText();
    }
    public void dismissKeyboard() {
        flushComposing();
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
    }
    @Override public boolean onKeyPreIme(int code,KeyEvent e) {
        // Keyboards of Android see every key first, and some keep those of a controller.
        if(DesktopPads.INSTANCE.key(e)) return true;
        if(code==KeyEvent.KEYCODE_ESCAPE && e.getDeviceId()!=KeyCharacterMap.VIRTUAL_KEYBOARD)
            return dispatchKeyEvent(e);
        return super.onKeyPreIme(code,e);
    }
    public void keyboard() {
        requestFocus();
        post(()->{ if(!closed && frames.active() && !controlsOpen && hasFocus() && hasWindowFocus())
            getContext().getSystemService(InputMethodManager.class).showSoftInput(this,0); });
    }
    private void stroke(int sym) {
        if(sym!=0) modifiedKey(nextModifiers.take(),sym);
    }
    private static int keySym(int k) {
        if(k>=KeyEvent.KEYCODE_F1 && k<=KeyEvent.KEYCODE_F12) return 0xffbe+k-KeyEvent.KEYCODE_F1;
        switch(k) {
            case KeyEvent.KEYCODE_PAGE_UP:return 0xff55;
            case KeyEvent.KEYCODE_PAGE_DOWN:return 0xff56;
            case KeyEvent.KEYCODE_MOVE_HOME:return 0xff50;
            case KeyEvent.KEYCODE_MOVE_END:return 0xff57;
            case KeyEvent.KEYCODE_INSERT:return 0xff63;
            case KeyEvent.KEYCODE_META_LEFT:return 0xffeb;
            case KeyEvent.KEYCODE_META_RIGHT:return 0xffec;
            case KeyEvent.KEYCODE_CAPS_LOCK:return 0xffe5;
            case KeyEvent.KEYCODE_NUMPAD_ENTER:return 0xff0d;
            case KeyEvent.KEYCODE_ENTER:return 0xff0d;
            case KeyEvent.KEYCODE_DEL:return 0xff08;
            case KeyEvent.KEYCODE_FORWARD_DEL:return 0xffff;
            case KeyEvent.KEYCODE_TAB:return 0xff09;
            case KeyEvent.KEYCODE_ESCAPE:return 0xff1b;
            case KeyEvent.KEYCODE_DPAD_LEFT:return 0xff51;
            case KeyEvent.KEYCODE_DPAD_UP:return 0xff52;
            case KeyEvent.KEYCODE_DPAD_RIGHT:return 0xff53;
            case KeyEvent.KEYCODE_DPAD_DOWN:return 0xff54;
            case KeyEvent.KEYCODE_SHIFT_LEFT:return 0xffe1;
            case KeyEvent.KEYCODE_SHIFT_RIGHT:return 0xffe2;
            case KeyEvent.KEYCODE_CTRL_LEFT:return 0xffe3;
            case KeyEvent.KEYCODE_CTRL_RIGHT:return 0xffe4;
            case KeyEvent.KEYCODE_ALT_LEFT:return 0xffe9;
            case KeyEvent.KEYCODE_ALT_RIGHT:return 0xffea;
            case KeyEvent.KEYCODE_MENU:return 0xff67;
            case KeyEvent.KEYCODE_BREAK:return 0xff13;
            case KeyEvent.KEYCODE_SCROLL_LOCK:return 0xff14;
            default:return 0;
        }
    }
    // A held backspace can first consume the IME's private composition and
    // then repeat against the guest. Only positive values are X key symbols.
    private static final int LOCAL_BACKSPACE=-1;
    private final android.util.SparseIntArray held=new android.util.SparseIntArray();
    private int accent;
    private Runnable applicationMenu;
    private int standaloneMeta=-1;
    public void setApplicationMenu(Runnable callback) { applicationMenu=callback; }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if(focus) {
            resumeLayout();
            // Android only lets the focused window look at the clipboard.
            if(shareClipboard && displayed && !closed) shareAndroidText();
        } else {
            pauseLayout();
            releaseInput();
        }
    }
    @Override protected void onFocusChanged(boolean focused,int direction,android.graphics.Rect previous) {
        super.onFocusChanged(focused,direction,previous);
        if(!focused) releaseInput();
    }
    private void releaseInput() {
        freeMouse();
        if(pads!=null) pads.release();
        nextModifiers.take();
        if(imeConnection!=null) imeConnection.composing="";
        for(int i=0;i<held.size();i++) {
            int k=held.valueAt(i);
            if(k>0) send(c->c.key(k,false));
        }
        held.clear(); accent=0; standaloneMeta=-1;
        cancelGesture();
        stopFling();
        triple.end();
        if(penButton!=0) { penButton=0; pointer(0,x,y); }
        wheelX=wheelY=0;
        synchronized(motionLock) { tail=null; samples.reset(); }
        if(mouseButtons!=0) pointer(0,x,y);
        mouseButtons=0;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k=e.getKeyCode();
        if(!frames.active() || controlsOpen || closed || wire==null || !hasWindowFocus() ||
                k==KeyEvent.KEYCODE_BACK || k==KeyEvent.KEYCODE_HOME)
            return super.dispatchKeyEvent(e);
        if(e.getAction()==KeyEvent.ACTION_MULTIPLE && k==KeyEvent.KEYCODE_UNKNOWN && e.getCharacters()!=null)
            return type(e.getCharacters());
        boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        // Repeat the original symbol even when a modifier or a dead accent changed.
        // On key-up the server must see exactly the symbol that was pressed.
        if(down && held.indexOfKey(k)>=0) {
            int previous=held.get(k);
            if(e.getRepeatCount()>0 && previous!=LOCAL_BACKSPACE) {
                if(previous>0) send(c->c.key(previous,true));
                return true;
            }
            held.delete(k);
            if(previous>0) send(c->c.key(previous,false));
        }
        if(down && e.getRepeatCount()==0) {
            boolean meta=k==KeyEvent.KEYCODE_META_LEFT || k==KeyEvent.KEYCODE_META_RIGHT;
            standaloneMeta=meta && held.size()==0 ? k : -1;
        }
        if(e.getAction()==KeyEvent.ACTION_UP && held.indexOfKey(k)>=0) {
            int old=held.get(k); held.delete(k);
            if(old>0) send(c->c.key(old,false));
            if(k==standaloneMeta) {
                standaloneMeta=-1;
                if(!e.isCanceled() && applicationMenu!=null) applicationMenu.run();
            }
            return true;
        }
        int sym=keySym(k);
        if(!e.isNumLockOn()) {
            if(k>=KeyEvent.KEYCODE_NUMPAD_0 && k<=KeyEvent.KEYCODE_NUMPAD_9)
                sym=DesktopInput.keypadNavigation(k-KeyEvent.KEYCODE_NUMPAD_0);
            else if(k==KeyEvent.KEYCODE_NUMPAD_DOT) sym=0xffff;
        }
        // Keep typing order when switching from a composing IME to a hardware
        // keyboard. Flush before modifiers so Ctrl/Alt cannot affect this text.
        if(down && (sym!=0 || e.isPrintingKey() || k==KeyEvent.KEYCODE_SPACE) &&
                imeConnection!=null && !imeConnection.composing.isEmpty()) {
            if(k==KeyEvent.KEYCODE_ESCAPE) imeConnection.composing="";
            else if(k==KeyEvent.KEYCODE_DEL && e.hasNoModifiers()) {
                imeConnection.deleteSurroundingTextInCodePoints(1,0);
                held.put(k,LOCAL_BACKSPACE);
                return true;
            } else flushComposing();
        }
        if(down && accent!=0 && sym!=0 && !KeyEvent.isModifierKey(k)) {
            accent=0;
            if(k==KeyEvent.KEYCODE_DEL) { held.put(k,LOCAL_BACKSPACE); return true; }
        }
        if(sym==0 && (e.isPrintingKey() || k==KeyEvent.KEYCODE_SPACE)) {
            int unicode=e.getUnicodeChar(e.getMetaState() & ~(KeyEvent.META_CTRL_MASK|KeyEvent.META_META_MASK));
            if(unicode==0) unicode=e.getUnicodeChar(0);
            if((unicode & KeyCharacterMap.COMBINING_ACCENT)!=0) {
                if(down) {
                    int next=unicode & KeyCharacterMap.COMBINING_ACCENT_MASK;
                    if(accent!=0) stroke(DesktopInput.symbol(accent));
                    accent=next==accent ? 0 : next;
                    held.put(k,0);
                }
                return true;
            }
            if(down && accent!=0) {
                int composed=KeyCharacterMap.getDeadChar(accent,unicode);
                if(composed!=0) unicode=composed; else stroke(DesktopInput.symbol(accent));
                accent=0;
            }
            if(unicode>0) sym=DesktopInput.symbol(unicode);
        }
        if(sym==0 || !down) return super.dispatchKeyEvent(e);
        int mask=KeyEvent.isModifierKey(k) ? 0 : nextModifiers.take();
        if(mask!=0) {
            modifiedKey(mask,sym);
            held.put(k,0);
            return true;
        }
        final int value=sym;
        held.put(k,value);
        send(c->c.key(value,true));
        return true;
    }
    @Override public boolean onCheckIsTextEditor() { return true; }
    @Override public InputConnection onCreateInputConnection(EditorInfo info) {
        info.inputType=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        info.imeOptions=EditorInfo.IME_FLAG_NO_FULLSCREEN|EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NONE;
        imeConnection=new DesktopConnection();
        return imeConnection;
    }

    private boolean type(CharSequence text) {
        if(text==null || text.length()>4096) return false;
        if(text.length()>0) {
            String s=text.toString();
            int mask=withoutPhysicalKeys(nextModifiers.take());
            send(c->c.text(s,mask));
        }
        return true;
    }

    private final class DesktopConnection extends BaseInputConnection {
        private String composing="";
        DesktopConnection() { super(DesktopSurface.this,false); }
        private boolean active() {
            return imeConnection==this && !closed && frames.active() && !controlsOpen && hasFocus() && hasWindowFocus();
        }
        @Override public void closeConnection() {
            if(imeConnection==this) {
                finishComposingText();
                imeConnection=null;
            }
            composing="";
            super.closeConnection();
        }
        @Override public boolean setComposingText(CharSequence text,int cursor) {
            if(!active() || text==null || text.length()>4096) return false;
            composing=text.toString();
            return true;
        }
        @Override public boolean finishComposingText() { return commitText(composing,1); }
        @Override public boolean commitText(CharSequence text,int cursor) {
            if(!active() || !DesktopSurface.this.type(text)) return false;
            composing="";
            return true;
        }
        @Override public boolean deleteSurroundingText(int before,int after) {
            return delete(before,after,false);
        }
        @Override public boolean deleteSurroundingTextInCodePoints(int before,int after) {
            return delete(before,after,true);
        }
        private boolean delete(int before,int after,boolean byCodePoint) {
            if(!active() || before<0 || after<0) return false;
            if(!composing.isEmpty() && before>0) {
                int keep=DesktopInput.keepPrefix(composing,before,byCodePoint);
                before=Math.max(0,before-(byCodePoint ? composing.codePointCount(keep,composing.length())
                                                      : composing.length()-keep));
                composing=composing.substring(0,keep);
            }
            // One queue entry even for a large deletion requested by the IME.
            int back=Math.min(before,256), forward=Math.min(after,256);
            if(back!=0 || forward!=0) {
                int mask=withoutPhysicalKeys(nextModifiers.take());
                send(c->c.delete(back,forward,mask));
            }
            return true;
        }
        @Override public boolean performEditorAction(int action) {
            if(!finishComposingText()) return false;
            stroke(0xff0d);
            return true;
        }
        @Override public boolean sendKeyEvent(KeyEvent e) {
            if(!active()) return false;
            return DesktopSurface.this.dispatchKeyEvent(e);
        }
    }
}
