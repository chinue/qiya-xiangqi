#pragma once
#include "board_review.h"
#include "weights/angles.h"

static XQ8 *angle_net(Chess *ctx) {
  if (!ctx->angles) {
    XQ8 *net = calloc(1, sizeof(*net));
    if (!net || !init_net(net, &xq_angles, ctx->backend)) {
      free(net);
      return NULL;
    }
    ctx->angles = net;
  }
  return ctx->angles;
}

// The verifier sees non-cardinal rotations during training. Give it a vote
// only for real discs with ambiguous readings; never add or move a piece.
static void angle_vote(Chess *ctx, const uint8_t *crop, const XqPiece *point,
                       float *scores) {
  int old = top_class(scores);
  if (!point->occupied || point->score < .50f || old == 14 ||
      scores[old] > .91f)
    return;
  int royal = old == 3 || old == 10;
  int cell = point->row * 9 + point->col;
  if (royal && (legal(old, cell, 0) || legal(old, cell, 1)))
    return;
  if (!angle_net(ctx))
    return;
  float votes[15];
  if (xq8_predict(ctx->angles, crop, 1, 4, votes))
    return;
  int k = top_class(votes);
  if (k == old || k == 14 || k == 3 || k == 10 || (old < 7) != (k < 7))
    return;
  if (!legal(k, cell, 0) && !legal(k, cell, 1))
    return;
  if (royal ? votes[k] > .40f
            : (votes[k] > .90f || (scores[old] < .50f && votes[k] > .50f) ||
               (scores[old] < .65f && votes[k] > .65f) ||
               (scores[old] < .75f && votes[k] > .80f && scores[k] > .10f)))
    memcpy(scores, votes, sizeof(votes));
}

static void review_ink(Chess *ctx, int n, const float *scores, uint8_t *labels,
                       const uint8_t *reasons) {
  // A faint inscription can resemble the opposite ink cluster. Require
  // the rotated verifier to agree before undoing a color-only correction.

  for (int i = 0; i < n; i++) {
    if (reasons[i] != 1)
      continue;
    int k = top_class(scores + 15 * i);
    if (k >= 14 || labels[i] != opposite[k] || scores[15 * i + k] < .65f)
      continue;
    float vote[15];
    if (angle_net(ctx) &&
        !xq8_predict(ctx->angles, ctx->crops + 6912 * i, 1, 4, vote) &&
        top_class(vote) == k && vote[k] > .55f) {
      int count = 0;
      for (int j = 0; j < n; j++)
        count += labels[j] == k;
      if (count < limits[k])
        labels[i] = k;
    }
  }
}
