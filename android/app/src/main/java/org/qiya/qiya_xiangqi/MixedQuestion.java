package org.qiya.qiya_xiangqi;

import java.util.Random;

final class MixedQuestion {
    final String expression;
    final int answer;

    MixedQuestion(Random random) {
        int left = 2 + random.nextInt(8);
        int right = 2 + random.nextInt(8);
        boolean multiply = random.nextBoolean();
        int result = multiply ? left * right : left;
        String term = multiply ? left + " × " + right : (left * right) + " ÷ " + right;
        boolean add = random.nextBoolean();
        int start = 1 + random.nextInt(15);
        if (!add) start += result;
        expression = start + (add ? " + " : " − ") + term + " = ?";
        answer = add ? start + result : start - result;
    }
}
