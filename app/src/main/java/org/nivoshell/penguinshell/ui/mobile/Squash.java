// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/**
 * The visible shape of a rubber disc. Contacts keep using perfect circles, so
 * a wobble can never push a neighbour or keep a pile awake.
 *
 * A squash has an axis but no direction: pressing from the left or from the
 * right is the same shape. Store it with a doubled angle. Two opposite presses
 * then add up, and two perpendicular ones cancel into an even shrink.
 */
final class Squash {
    static final float MAX = .40f;
    private static final float STIFFNESS = 1150f, DAMPING = 17f;
    // Current shape, its rate of change and the shape requested by this frame.
    private float x, y, vx, vy, goalX, goalY;
    private float squeeze, goalSqueeze;
    private float leanX, leanY, goalLeanX, goalLeanY;

    /** Flatten along the contact normal. Depth is a share of the diameter. */
    void press(float depth, float nx, float ny) {
        depth = Math.min(depth, .5f);
        goalX -= depth * (nx*nx - ny*ny);
        goalY -= depth * 2 * nx*ny;
        goalSqueeze += depth;
    }

    /** Stretch along a fast flight. Slow drifting stays perfectly round. */
    void fly(float speedX, float speedY, float softness) {
        float speed2 = speedX*speedX + speedY*speedY;
        if (speed2 < 260 * 260) return;
        float speed = (float) Math.sqrt(speed2);
        float amount = softness * Math.min(.17f, (speed - 260) * .00011f) / speed2;
        goalX += amount * (speedX*speedX - speedY*speedY);
        goalY += amount * 2 * speedX*speedY;
    }

    /** A brief kick along the contact normal. The spring turns it into a wobble. */
    void hit(float strength, float nx, float ny) {
        float power = 12.5f * strength;
        vx -= power * (nx*nx - ny*ny);
        vy -= power * 2 * nx*ny;
        float speed2 = vx*vx + vy*vy;
        if (speed2 > 15 * 15) {
            float scale = 15 / (float) Math.sqrt(speed2);
            vx *= scale;
            vy *= scale;
        }
    }

    /** Keep the flattened side of a trapped disc against the edge it touches. */
    void lean(float side, float end, float radius) {
        float across = Math.max(0, -goalX), down = Math.max(0, goalX);
        goalLeanX = side * radius * Math.min(across, MAX);
        goalLeanY = end * radius * Math.min(down, MAX);
    }

    void advance(float dt) { advance(dt, false); }

    /** When calm, the shape settles once, with no overshoot. */
    void advance(float dt, boolean calm) {
        float damping = calm ? 62 : DAMPING, stiffness = calm ? 900 : STIFFNESS;
        if (goalX == 0 && goalY == 0 && goalSqueeze == 0 && isRound()) {
            x = y = vx = vy = squeeze = leanX = leanY = 0;
            return;
        }
        int steps = Math.max(1, (int) Math.ceil(dt * 120 - .12f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            vx += h * (stiffness * (goalX - x) - damping * vx);
            vy += h * (stiffness * (goalY - y) - damping * vy);
            x += h * vx;
            y += h * vy;
        }
        float follow = 1 - (float) Math.exp(-24 * dt);
        squeeze += (Math.min(goalSqueeze, .8f) - squeeze) * follow;
        leanX += (goalLeanX - leanX) * follow;
        leanY += (goalLeanY - leanY) * follow;
        goalX = goalY = goalSqueeze = goalLeanX = goalLeanY = 0;
    }

    private boolean isRound() {
        return x*x + y*y < 1e-6f && vx*vx + vy*vy < 4e-4f && squeeze < .002f
                && leanX*leanX + leanY*leanY < .01f;
    }

    void clear() {
        x = y = vx = vy = goalX = goalY = squeeze = goalSqueeze = 0;
        leanX = leanY = goalLeanX = goalLeanY = 0;
    }

    /** How far the disc is from a circle, in [0, MAX]. */
    float amount(float softness) {
        return Math.min(MAX, (float) Math.sqrt(x*x + y*y) * Math.min(1, .35f + softness));
    }

    /** Clockwise angle of the longest axis, in radians. */
    float axis() { return .5f * (float) Math.atan2(y, x); }

    static float along(float amount) { return 1 + .72f * amount; }
    static float across(float amount) { return 1 - amount; }

    /** Pressure from every side leaves no free axis. The whole disc shrinks a little. */
    float shrink() {
        float even = squeeze - (float) Math.sqrt(x*x + y*y);
        return even <= .02f ? 1 : 1 - Math.min(.16f, .42f * (even - .02f));
    }

    float leanX() { return leanX; }
    float leanY() { return leanY; }
    /** Load under the finger, for haptics. */
    float pressure() { return squeeze; }
}
