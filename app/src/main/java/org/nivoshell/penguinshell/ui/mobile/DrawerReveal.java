// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/**
 * Render-only transition. The two physics worlds keep their own positions.
 * Each pin that exists in both worlds travels between its two real positions.
 */
final class DrawerReveal {
    float x, y, progress, drawX, drawY, scale, opacity;
    boolean expanding;
    /** Short travel with one soft rebound, instead of the long arcs of the showy style. */
    boolean calm;
    // The page is a body on a spring. The finger can hold it anywhere on the way, and
    // letting go hands over its speed. The goal is 1 for the new page and 0 for the old one.
    private static final float OPEN = 330, CLOSE = 400;
    private boolean active, held, back;
    private float speed, stiffness, damping;
    private long last;

    void start(Flow.Item origin, boolean expanding, long now) {
        if (origin == null) { end(); return; }
        startAt(origin.x, origin.y, expanding, now);
    }

    /** Swipe navigation has a physical origin even without a launcher button. */
    void startAt(float x, float y, boolean expanding, long now) {
        this.x = x;
        this.y = y;
        this.expanding = expanding;
        active = true;
        held = back = false;
        stiffness = expanding ? OPEN : CLOSE;
        // Only the calm page passes its place a little. The long arcs of the other style end by themselves.
        damping = 2 * (float) Math.sqrt(stiffness) * (calm ? expanding ? .66f : .82f : 1);
        speed = 0;
        last = now;
        progress = 0;
    }

    void end() { active = held = back = false; speed = 0; progress = 1; }

    boolean isActive() { return active; }
    boolean isHeld() { return held; }
    /** The old page is back in its place and waits for its owner to put it there for good. */
    boolean hasReturned() { return active && back && progress == 0; }

    /** The finger owns the page, from 0 to 1. Both ends give way a little, as rubber does. */
    void hold(float at) {
        if (!active) return;
        held = true;
        back = false;
        speed = 0;
        progress = at < 0 ? 0 : at <= 1 ? at : 1 + .12f * (1 - 1 / (1 + 2 * (at - 1)));
    }

    /** Let go at a speed in pages per second. */
    void release(float speed, boolean forward, long now) {
        if (!active) return;
        held = false;
        back = !forward;
        this.speed = Math.max(-9, Math.min(9, speed));
        last = now;
    }

    boolean update(long now) {
        if (!active) return false;
        float dt = Math.max(0, Math.min(.064f, (now - last) * .001f));
        last = now;
        if (held || dt == 0) return true;
        float goal = back ? 0 : 1;
        // Short steps keep the same path at 60 and 120 Hz.
        int steps = Math.max(1, (int) Math.ceil(dt / .004f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            speed += (stiffness * (goal - progress) - damping * speed) * h;
            progress += speed * h;
        }
        if (back) {
            if (progress <= .004f) { progress = 0; speed = 0; }
        } else if (Math.abs(1 - progress) < .002f && Math.abs(speed) < .05f) { end(); return false; }
        return true;
    }

    /** Smooth start, long deceleration and zero velocity at the destination. */
    private static float arrive(float t) {
        float r = 1 - t;
        return 1 - r*r*r*r*r*(1 + 5*t);
    }

    private static float fade(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t*t*(3 - 2*t);
    }

    void place(float targetX, float targetY, int index) {
        if (calm) {
            // The page opens around the finger. Far icons follow a few frames later.
            float dx = x - targetX, dy = y - targetY;
            float distance = (float) Math.sqrt(dx*dx + dy*dy);
            float late = expanding ? Math.min(.26f, distance * .00036f) : 0;
            float t = Math.max(0, (progress - late) / (1 - late));
            float left = 1 - t;
            float reach = Math.min(.16f, 54 / Math.max(distance, 1)) * left;
            drawX = targetX + dx * reach;
            drawY = targetY + dy * reach;
            scale = 1 - (expanding ? .42f : .16f) * left;
            opacity = fade(t * 3.4f);
            return;
        }
        float dx = targetX - x, dy = targetY - y;
        // Nearby icons appear first. No dependencies on app enumeration order.
        float distance = (float) Math.sqrt(dx*dx + dy*dy);
        float delay = expanding ? Math.min(.13f, distance * .00018f) : .08f;
        float t = Math.max(0, Math.min(1, (progress - delay) / (1 - delay)));
        float r = 1 - t;
        float spread = arrive(t);
        // The arc peaks before the spread settles. Bound lateral travel on tablets.
        float arc = (expanding ? .95f : -.65f) * t*t*r*r*r * Math.min(1, 680f / Math.max(distance,1));
        drawX = x + dx*spread - dy*arc;
        drawY = y + dy*spread + dx*arc;
        // A little lift near the end. Nothing visible starts at full size.
        scale = (1 + 1.12f*r*r - 2.12f*r*r*r) * fade(t * 5);
        opacity = fade((t - .025f) * 2.85f);
    }

    void pin(Flow.Item from, Flow.Item to) {
        float t = calm ? progress : arrive(progress);
        drawX = from.x + (to.x - from.x) * t;
        drawY = from.y + (to.y - from.y) * t;
        scale = (from.size + (to.size - from.size) * t) / to.size;
        opacity = 1;
    }

    /** Outgoing apps return to the drawer control. Old controls gently recede. */
    void outgoing(Flow.Item from) {
        if (calm) {
            // Going in, the old page recedes. Coming back, it falls towards the finger.
            float t = fade(progress * (expanding ? 2.2f : 1.7f));
            float dx = x - from.x, dy = y - from.y;
            float near = Math.min(.14f, 48 / Math.max((float) Math.sqrt(dx*dx + dy*dy), 1));
            drawX = from.x + dx * near * (expanding ? -.4f * t : t);
            drawY = from.y + dy * near * (expanding ? -.4f * t : t);
            scale = 1 - (expanding ? .14f : .34f) * t;
            opacity = 1 - t;
            return;
        }
        float t = expanding ? fade(progress * 2.4f) : fade(progress * 1.45f);
        float travel = t * (expanding ? .12f : 1);
        float dx = x - from.x, dy = y - from.y;
        float arc = expanding ? 0f : -.48f * t*t * (1-t)*(1-t);
        drawX = from.x + dx*travel - dy*arc;
        drawY = from.y + dy*travel + dx*arc;
        scale = 1 - t * (expanding ? .32f : .89f);
        opacity = 1 - t;
    }
}
