package com.movementbreaks;

import java.util.Random;

/** The pool of movement prompts. Varied so the nudge does not become background noise. */
final class Moves {

    private static final String[] MOVES = {
            "20 jumping jacks, then sit back down.",
            "Jump on the spot for 30 seconds.",
            "15 squats — slow on the way down.",
            "March in place for one minute.",
            "10 calf raises, then touch your toes.",
            "30 seconds of high knees.",
            "10 wall push-ups.",
            "Shoulder rolls and a neck stretch, 30 seconds each way.",
            "Reach for the ceiling, then your toes — 10 times.",
            "Walk to the window and back.",
            "15 squats and one deep breath.",
            "Hamstring stretch, 30 seconds each leg.",
            "Walk around the room for a full minute.",
            "20 jumping jacks — you will feel it in your legs.",
            "Stand on one leg for 30 seconds, then swap."
    };

    private static final Random RANDOM = new Random();

    private Moves() {
    }

    static String random() {
        return MOVES[RANDOM.nextInt(MOVES.length)];
    }
}
