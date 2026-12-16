#pragma once
#include "features.h"
#include "weights/review.h"

// Feed the reviewer's posterior into the existing colour and legality checks.
// Only the Dual four-view classifier was used when mining training samples.
static int review_crop(const uint8_t *crop, const XqPiece *p, float *prob) {
  float peak = 0;
  for (int k = 0; k < 15; ++k)
    peak = fmaxf(peak, prob[k]);
  if (peak > .94f && p->score >= .55f)
    return 0;
  float x[FEATURES], hidden[48], logits[15];
  features(crop, p, prob, x);
  for (int i = 0; i < 48; ++i) {
    float a = review_b1[i];
    for (int j = 0; j < FEATURES; ++j)
      a += review_w1[i * FEATURES + j] * x[j];
    hidden[i] = fmaxf(0, a);
  }
  for (int k = 0; k < 15; ++k) {
    float a = review_b2[k];
    for (int i = 0; i < 48; ++i)
      a += review_w2[k * 48 + i] * hidden[i];
    logits[k] = logf(prob[k] + .003f) + a;
  }
  softmax(logits, 15);
  // A subthreshold circle needs strong independent confirmation.
  if (!p->occupied) {
    float best = 0;
    for (int i = 0; i < 14; ++i)
      best = fmaxf(best, logits[i]);
    if (best < .90f) {

      int conflict = peak > prob[14] && logits[14] > .8f;
      memset(prob, 0, 15 * sizeof(float));
      prob[14] = 1;
      return conflict;
    }
  }
  int winner = 0, old = 0;
  for (int k = 1; k < 15; k++) {
    if (logits[k] > logits[winner])
      winner = k;
    if (prob[k] > prob[old])
      old = k;
  }
  if (p->occupied && winner != old) {
    if (winner == 14 && (logits[14] < .98f || (peak > .55f && prob[14] < .01f)))
      return 0;
    if (winner != 14 &&
        (logits[winner] < .90f || (peak > .45f && opposite[winner] != old) ||
         prob[winner] < .03f))
      return 0;
  }
  if (!p->occupied || winner != old)
    memcpy(prob, logits, sizeof(logits));
  return 0;
}
