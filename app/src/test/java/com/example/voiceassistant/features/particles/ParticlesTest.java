package com.example.voiceassistant.features.particles;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.listenviz.ListenState.S;

import org.junit.Test;

public class ParticlesTest {

    @Test
    public void samplerCountAndBounds() {
        MascotModel m = MascotModel.build(1600);
        assertTrue(m.count >= 1500 && m.count <= 1600);
        assertEquals(0, m.count % 2);
        int sum = 0;
        for (int b = 0; b < MascotModel.BUCKETS; b++) sum += m.bucketLen[b];
        assertEquals(m.count, sum);
        for (int i = 0; i < m.count; i++) {
            assertTrue(Math.abs(m.hx[i]) <= 1.0f);
            assertTrue(m.hy[i] >= -1.0f && m.hy[i] <= 0.85f);
        }
    }

    @Test
    public void samplerIsSymmetricAndDeterministic() {
        MascotModel m = MascotModel.build(1600);
        MascotModel again = MascotModel.build(1600);
        for (int i = 0; i < m.count; i++) {
            assertEquals(m.hx[i], again.hx[i], 0f);
            boolean found = false;
            for (int j = 0; j < m.count && !found; j++) {
                found = Math.abs(m.hx[j] + m.hx[i]) < 1e-4f && Math.abs(m.hy[j] - m.hy[i]) < 1e-4f;
            }
            assertTrue("no mirror for " + i, found);
        }
    }

    @Test
    public void hasEyesMouthCheeksAndEars() {
        MascotModel m = MascotModel.build(1600);
        int mouth = 0, eyes = 0, pupils = 0, cheeks = 0, ears = 0, pink = 0, yellow = 0, white = 0;
        for (int i = 0; i < m.count; i++) {
            switch (m.region[i]) {
                case MascotModel.R_MOUTH: mouth++; break;
                case MascotModel.R_EYE: eyes++; break;
                case MascotModel.R_PUPIL: pupils++; break;
                case MascotModel.R_CHEEK: cheeks++; break;
                case MascotModel.R_EAR: ears++; break;
                default: break;
            }
        }
        pink = m.bucketLen[MascotModel.B_PINK];
        yellow = m.bucketLen[MascotModel.B_YELLOW];
        white = m.bucketLen[MascotModel.B_WHITE];
        assertTrue(mouth > 80);
        assertTrue(eyes > 150);
        assertTrue(pupils > 40);
        assertTrue(cheeks > 40);
        assertTrue(ears > 60);
        assertTrue(pink > 80 && yellow > 40 && white > 100);
    }

    @Test
    public void eyesAreBigRoundAndLowerThanTheTopOfTheHead() {
        MascotModel m = MascotModel.build(1600);
        for (int i = 0; i < m.count; i++) {
            if (m.region[i] == MascotModel.R_EYE) {
                float dx = Math.abs(m.hx[i]) - MascotModel.EYE_X;
                float dy = m.hy[i] - MascotModel.EYE_Y;
                assertTrue(dx * dx / (MascotModel.EYE_RX * MascotModel.EYE_RX)
                        + dy * dy / (MascotModel.EYE_RY * MascotModel.EYE_RY) <= 1.02f);
            }
            if (m.region[i] == MascotModel.R_MOUTH) {
                assertTrue(m.hy[i] >= MascotModel.MOUTH_Y - 0.001f);
                assertTrue(Math.abs(m.hx[i]) <= MascotModel.MOUTH_HALF + 0.001f);
            }
        }
    }

    @Test
    public void springSettlesAtHomeInEveryRestingState() {
        FaceSim sim = new FaceSim(MascotModel.build(600));
        sim.layout(100, 100, 100);
        for (int i = 0; i < 20; i++) sim.vx[i] = 500f;
        for (int i = 0; i < 200; i++) sim.step(0.016f, 0f, S.IDLE, 0f, 1f);
        // bob and drift are small: the dots end up close to home
        assertTrue(sim.maxError() < 10f);
    }

    @Test
    public void errorShakesThenReturns() {
        FaceSim sim = new FaceSim(MascotModel.build(600));
        sim.layout(100, 100, 100);
        float peak = 0;
        for (int i = 0; i < 20; i++) {
            sim.step(0.016f, 0.05f + i * 0.016f, S.ERROR, 0f, 1f);
            peak = Math.max(peak, sim.maxError());
        }
        assertTrue(peak > 1.5f);
        for (int i = 0; i < 400; i++) sim.step(0.016f, 2f + i * 0.016f, S.ERROR, 0f, 1f);
        assertTrue(sim.maxError() < 70f); // mouth is a round "o" now, so some dots sit away from the smile
    }

    @Test
    public void errorMakesRoundMouth() {
        FaceSim sim = new FaceSim(MascotModel.build(800));
        sim.layout(0, 0, 100);
        for (int i = 0; i < 300; i++) sim.step(0.016f, 2f + i * 0.016f, S.ERROR, 0f, 1f);
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        for (int i = 0; i < sim.model.count; i++) {
            if (sim.model.region[i] != MascotModel.R_MOUTH) continue;
            minX = Math.min(minX, sim.pos[2 * i]);
            maxX = Math.max(maxX, sim.pos[2 * i]);
            minY = Math.min(minY, sim.pos[2 * i + 1]);
            maxY = Math.max(maxY, sim.pos[2 * i + 1]);
        }
        assertTrue((maxX - minX) < 20f);                  // narrower than the smile (40 px)
        assertTrue((maxY - minY) > 6f);
    }

    @Test
    public void thinkingMakesHaloAndLooksUp() {
        FaceSim sim = new FaceSim(MascotModel.build(600));
        sim.layout(0, 0, 100);
        for (int i = 0; i < 200; i++) sim.step(0.016f, 0.1f + i * 0.016f, S.THINKING, 0f, 1f);
        assertEquals(1, sim.extraKind);
        float minY = 1e9f, maxY = -1e9f;
        for (int i = 0; i < FaceSim.EXTRA; i++) {
            minY = Math.min(minY, sim.extra[2 * i + 1]);
            maxY = Math.max(maxY, sim.extra[2 * i + 1]);
        }
        assertTrue(maxY < 0f); // the halo is above the head centre
        assertTrue(maxY - minY > 10f);
        // pupils sit higher than at rest
        float up = 0;
        int n = 0;
        for (int i = 0; i < sim.model.count; i++) {
            if (sim.model.region[i] == MascotModel.R_PUPIL) {
                up += sim.pos[2 * i + 1] - sim.model.hy[i] * 100f;
                n++;
            }
        }
        assertTrue(up / n < -3f);
    }

    @Test
    public void pausedClosesEyesAndShowsZzz() {
        FaceSim sim = new FaceSim(MascotModel.build(800));
        sim.layout(0, 0, 100);
        for (int i = 0; i < 300; i++) sim.step(0.016f, 0.4f + i * 0.016f, S.PAUSED, 0f, 1f);
        assertEquals(2, sim.extraKind);
        float minY = 1e9f, maxY = -1e9f;
        for (int i = 0; i < sim.model.count; i++) {
            if (sim.model.region[i] != MascotModel.R_EYE) continue;
            minY = Math.min(minY, sim.pos[2 * i + 1]);
            maxY = Math.max(maxY, sim.pos[2 * i + 1]);
        }
        assertTrue(maxY - minY < 12f); // eyes are thin arcs (open: about 38 px)
        float a = 0;
        for (int g = 0; g < FaceSim.EXTRA_GROUPS; g++) a += sim.extraAlpha(g);
        assertTrue(a > 0f);
        sim.step(0.016f, 5f, S.IDLE, 0f, 1f);
        assertEquals(0, sim.extraKind);
    }

    @Test
    public void speakingOpensMouth() {
        FaceSim sim = new FaceSim(MascotModel.build(800));
        sim.layout(0, 0, 100);
        float maxLow = -1e9f;
        for (int i = 0; i < 300; i++) {
            sim.step(0.016f, i * 0.016f, S.SPEAKING, 0f, 1f);
            for (int k = 0; k < sim.model.count; k++) {
                if (sim.model.region[k] == MascotModel.R_MOUTH) maxLow = Math.max(maxLow, sim.pos[2 * k + 1]);
            }
        }
        assertTrue(maxLow > (MascotModel.MOUTH_Y + MascotModel.SMILE_DEPTH + 0.06f) * 100f);
    }

    @Test
    public void listeningEarsFollowMicLevel() {
        FaceSim quiet = new FaceSim(MascotModel.build(600));
        FaceSim loud = new FaceSim(MascotModel.build(600));
        quiet.layout(0, 0, 100);
        loud.layout(0, 0, 100);
        for (int i = 0; i < 100; i++) {
            quiet.step(0.016f, 1f, S.LISTENING, 0f, 1f);
            loud.step(0.016f, 1f, S.LISTENING, 1f, 1f);
        }
        assertTrue(spread(loud) > spread(quiet) + 2f);
    }

    private static float spread(FaceSim s) {
        float lo = 1e9f, hi = -1e9f;
        for (int i = 0; i < s.model.count; i++) {
            if (s.model.region[i] == MascotModel.R_EAR && Math.abs(s.model.hx[i]) > 0.5f) {
                lo = Math.min(lo, Math.abs(s.pos[2 * i]));
                hi = Math.max(hi, Math.abs(s.pos[2 * i]));
            }
        }
        return hi - lo;
    }

    @Test
    public void blinkHappensAndEyesReopen() {
        boolean closed = false;
        for (int i = 0; i < 2000; i++) {
            float o = FaceBehaviour.blinkOpen(i * 0.01f);
            assertTrue(o >= 0f && o <= 1f);
            if (o < 0.1f) closed = true;
        }
        assertTrue(closed);
        assertEquals(1f, FaceBehaviour.blinkOpen(1.0f), 0f);
    }

    @Test
    public void behaviourMapping() {
        assertTrue(FaceBehaviour.of(S.LISTENING).pulse);
        assertTrue(FaceBehaviour.of(S.LISTENING).eyeScale > 1f);
        assertTrue(FaceBehaviour.of(S.THINKING).halo);
        assertTrue(FaceBehaviour.of(S.THINKING).lookUp);
        assertTrue(FaceBehaviour.of(S.SPEAKING).mouth);
        assertTrue(FaceBehaviour.of(S.PAUSED).sleepy);
        assertFalse(FaceBehaviour.of(S.PAUSED).blink);
        assertTrue(FaceBehaviour.of(S.PAUSED).frameDelayMs > 0);
        assertTrue(FaceBehaviour.of(S.ERROR).surprised);
        assertTrue(FaceBehaviour.of(S.ERROR).shake);
        assertTrue(FaceBehaviour.of(S.PAUSED).alpha < FaceBehaviour.of(S.IDLE).alpha);
        assertTrue(FaceBehaviour.of(S.IDLE).animated());
        assertFalse(FaceBehaviour.of(S.IDLE).halo);
        assertFalse(FaceBehaviour.of(S.IDLE).surprised);
        for (int i = 0; i < 100; i++) {
            float o = FaceBehaviour.mouthOpen(i * 0.05f);
            assertTrue(o >= 0f && o <= 1f);
        }
    }

    @Test
    public void frameBudgetDowngradesAndRecovers() {
        FrameBudget b = new FrameBudget();
        for (int i = 0; i < 15; i++) b.record(30f);
        assertTrue(b.fraction() < 0.6f);
        for (int i = 0; i < 100; i++) b.record(30f);
        assertTrue(b.fraction() >= 0.4f);
        for (int i = 0; i < 2000; i++) b.record(5f);
        assertEquals(1f, b.fraction(), 0.001f);
        FrameBudget ok = new FrameBudget();
        for (int i = 0; i < 100; i++) ok.record(12f);
        assertEquals(1f, ok.fraction(), 0f);
    }

    @Test
    public void activeCountIsEvenAndBounded() {
        assertEquals(0, FaceSim.activeCount(0, 0.5f));
        assertEquals(2, FaceSim.activeCount(10, 0.01f));
        assertEquals(10, FaceSim.activeCount(10, 1f));
        assertEquals(0, FaceSim.activeCount(10, 0.5f) % 2);
    }

    @Test
    public void spinnerTailFades() {
        assertTrue(SpinnerMath.alpha(0) > SpinnerMath.alpha(SpinnerMath.TAIL - 1));
        assertTrue(SpinnerMath.size(0) > SpinnerMath.size(SpinnerMath.TAIL - 1));
        assertTrue(SpinnerMath.angle(0, 0, 1f) > SpinnerMath.angle(0, 1, 1f));
    }
}
