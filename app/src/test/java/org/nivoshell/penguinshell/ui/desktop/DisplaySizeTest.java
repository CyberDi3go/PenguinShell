// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;
import org.junit.Test;
import static org.junit.Assert.*;
public final class DisplaySizeTest {
    @Test public void resumeHoldsViewportAcrossTransientSystemBarsAndIme() {
        DisplaySize.Viewport view=new DisplaySize.Viewport();
        assertFalse(view.hold(1080,2250));
        view.settle(1080,2250);
        view.pause();
        assertTrue(view.hold(1080,1900));
        view.resume(2000);
        assertTrue(view.hold(1080,1170));
        assertTrue(view.hold(1080,2110));
        assertEquals(1080,view.width());
        assertEquals(2250,view.height());
        assertEquals(260,view.delay(2000));
        assertEquals(130,view.delay(2130));
        // A late inset update still gets one normal debounce period.
        assertEquals(100,view.delay(2240));
        view.settle(1080,2250);
        assertFalse(view.hold(1080,1170));
        assertEquals(100,view.delay(2300));
    }

    @Test public void rotationAndSplitScreenCanReplaceTheSettledViewport() {
        DisplaySize.Viewport view=new DisplaySize.Viewport();
        view.settle(1080,2250);
        view.pause();
        view.resume(5000);
        assertFalse(view.hold(2250,1080));
        view.settle(2250,1080);
        assertFalse(view.hold(1360,1080));
        view.settle(1360,1080);
        view.pause();
        view.resume(5400);
        assertEquals(1360,view.width());
        assertTrue(view.hold(1360,920));
    }

    @Test public void fitsVisibleSpaceAboveKeyboardAndRecovers() {
        for(int[] area:new int[][]{{1080,2250,1170},{2340,1080,412},{2800,1240,390},{874,1980,890}}) {
            for(int mode=-1; mode<=1; mode++) {
                int[] before=DisplaySize.fit(area[0],area[1],3f,mode);
                int[] after=DisplaySize.fit(area[0],area[2],3f,mode);
                assertTrue(after[1]<before[1]);
                assertEquals(1d, (after[0]*1d/after[1])/(area[0]*1d/area[2]),.023);
                assertArrayEquals(before,DisplaySize.fit(area[0],area[1],3f,mode));
            }
        }
    }
    @Test public void keepsResolutionInsideProtocolLimits() {
        for(int x:new int[]{1,64,270,720,1080,1600,3200,8192})
            for(int y:new int[]{1,53,324,800,2300,3840,8192})
                for(int mode=-1;mode<=1;mode++) {
                    int[] s=DisplaySize.fit(x,y,2.65f,mode);
                    for(int v:s) assertTrue(v>=8 && v<=1800 && v%8==0);
                    assertTrue(s[0]*s[1]<1600000);
                }
    }
    @Test public void largerTextUsesFewerPixels() {
        int[] large=DisplaySize.fit(1080,2160,3,-1);
        int[] auto=DisplaySize.fit(1080,2160,3,0);
        int[] dense=DisplaySize.fit(1080,2160,3,1);
        assertTrue(large[0]<auto[0] && auto[0]<dense[0]);
    }

    @Test public void searchImeAndSideControlsDoNotMasqueradeAsRotation() {
        DisplaySize.Viewport view=new DisplaySize.Viewport();
        view.settle(1080,2250);
        view.pause();
        assertTrue(view.hold(1080,850));
        view.pauseForSearch();
        view.pause(); // Window focus can be lost after the search opens.
        assertTrue(view.hold(756,650));
        view.resume(2000);
        assertTrue(view.hold(756,650));
        assertFalse(view.hold(2250,1080)); // An actual rotation expands the width.
        view.settle(1080,2250);
        view.pause();
        assertFalse(view.hold(2250,1080));
    }

    @Test public void keyboardSlidesOverStationaryFrameUntilLastInset() {
        DisplaySize.Viewport view=new DisplaySize.Viewport();
        view.settle(1080,2400);
        for(int h=2399;h>1020;h-=23) assertTrue(view.slidingOver(1080,h));
        assertFalse(view.slidingOver(2400,1080));
        view.settle(1080,1020);
        assertFalse(view.slidingOver(1080,1020));
        assertFalse(view.slidingOver(1080,2400));
    }

    @Test public void fitsPhonesTabletsSplitsAndLandscapeKeyboardWithoutStretchingOrClipping() {
        DisplaySize.Projection p=new DisplaySize.Projection();
        for(int[] area:new int[][]{{540,1170},{720,1600},{1080,2400},{1080,2340},{1220,2712},
                {1440,3200},{1812,2176},{2560,1600},{1440,640},{2240,329},{1920,170},
                {1080,1036},{1164,410},{900,3148},{1048,2373},{327,537},{318,302}}) {
            int x=area[0],y=area[1];
            for(float density:new float[]{1f,1.40625f,2.65f,3.5f,4f}) {
                for(int mode=-1;mode<=1;mode++) {
                    int[] s=DisplaySize.fit(x,y,density,mode);
                    p.place(x,y,s[0],s[1],1f);
                    assertTrue(p.fills);
                    assertEquals(p.width/s[0],p.height/s[1],.0001);
                    assertTrue(p.left>=-.001 && p.top>=-.001);
                    assertTrue(p.left+p.width<=x+.001 && p.top+p.height<=y+.001);
                    assertEquals(0,DesktopInput.pixel(0,p.left,p.width,s[0]));
                    assertEquals(s[1]-1,DesktopInput.pixel(y,p.top,p.height,s[1]));
                }
            }
        }
        assertTrue(DisplaySize.fit(1080,2340,3f,0)[0]>=640);
    }

    @Test public void oldOrientationNeverFillsWithStretchedEdges() {
        DisplaySize.Projection p=new DisplaySize.Projection();
        p.place(2400,1080,648,1440,1);
        assertFalse(p.fills);
        assertEquals(1080,p.height,.001);
        assertEquals(486,p.width,.001);
    }

    @Test public void zoomKeepsTheSameContentCentredAcrossIntermediateFrames() {
        DisplaySize.Projection p=new DisplaySize.Projection();
        p.place(1080,2400,648,1440,2f);
        p.move(270,-600,1f);
        p.place(1080,2400,648,1440,2f);
        assertEquals(.375,(540-p.left)/p.width,.0001);
        assertEquals(.625,(1200-p.top)/p.height,.0001);
        p.place(2400,1080,648,1440,2f);
        p.place(2400,1080,1440,648,2f);
        assertEquals(.375,(1200-p.left)/p.width,.0001);
        assertEquals(.625,(540-p.top)/p.height,.0001);
        p.reset();
        p.place(1080,2400,648,1440,1f);
        assertEquals(0,p.left,.001);
        assertEquals(0,p.top,.001);
    }

    @Test public void cameraOnlyMovesObstructedPanelEnds() {
        // Camera hole at upper left. Both edges can use the same local coordinates.
        assertEquals(11,DisplaySize.panelInset(1080,2400,1440,24,109,18,98));
        assertEquals(0,DisplaySize.panelInset(1080,2400,1440,971,1056,18,98));
        // Central notch, side camera after rotation, cutout outside this window.
        assertEquals(0,DisplaySize.panelInset(1080,2400,1440,430,650,0,85));
        assertEquals(0,DisplaySize.panelInset(2400,1080,648,0,105,467,596));
        assertEquals(0,DisplaySize.panelInset(720,1600,1440,-200,-100,-150,0));
        // The guest panel ends exactly 80 display pixels below the top.
        assertEquals(0,DisplaySize.panelInset(2400,1080,648,0,105,80,150));
        assertEquals(5,DisplaySize.panelInset(2400,1080,648,0,105,79,150));
    }

    @Test public void externalMonitorShowsFullHdOnlyWithMostSpace() {
        assertArrayEquals(new int[]{1920,1080},DisplaySize.fit(1920,1080,1f,1));
        assertArrayEquals(new int[]{1920,1080},DisplaySize.fit(3840,2160,1.5f,1));
        for(int[] view:new int[][]{{1920,1080},{2560,1080},{3440,1440},{1080,1920},{1280,1024},{2048,1536}}) {
            int[] size=DisplaySize.fit(view[0],view[1],1f,1);
            // DesktopWire refuses anything past these limits.
            assertTrue(size[0]<=1920 && size[1]<=1920 && size[0]*size[1]<=2097152);
            for(int mode=-1;mode<=0;mode++) {
                int[] other=DisplaySize.fit(view[0],view[1],1f,mode);
                assertTrue(other[0]<=1800 && other[1]<=1800);
            }
        }
        assertTrue(DisplaySize.fit(3088,1440,3.5f,1)[0]<=1800);
    }
}
