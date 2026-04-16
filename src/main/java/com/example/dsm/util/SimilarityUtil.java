package com.example.dsm.util;

public final class SimilarityUtil {
  private SimilarityUtil() {
  }

  /**
   * Cosine similarity between two vectors v and w:
   *
   * cos(v,w) = (v · w) / (||v|| * ||w||)
   * where:
   * - v · w = sum_i (v_i * w_i)
   * - ||v|| = sqrt(sum_i v_i^2)
   *
   * For binary vectors (0/1), this is still valid:
   * - v_i^2 = v_i
   */
  public static double cosineSimilarity(double[] v, double[] w) {
    if (v.length != w.length) {
      throw new IllegalArgumentException("Vector lengths differ");
    }

    double dot = 0.0;
    double normV = 0.0;
    double normW = 0.0;

    for (int i = 0; i < v.length; i++) {
      double vi = v[i];
      double wi = w[i];
      dot += vi * wi;
      normV += vi * vi;
      normW += wi * wi;
    }

    if (normV == 0.0 || normW == 0.0) {
      return 0.0; // no overlap (or one vector is all zeros)
    }

    return dot / (Math.sqrt(normV) * Math.sqrt(normW));
  }

  /**
   * Jaccard similarity between two binary vectors:
   *
   * J = |A ∩ B| / |A ∪ B|
   * where A = { i | v_i = 1 } and B = { i | w_i = 1 }.
   */
  public static double jaccardSimilarityBinary(double[] v, double[] w) {
    if (v.length != w.length) {
      throw new IllegalArgumentException("Vector lengths differ");
    }

    int intersection = 0;
    int union = 0;

    for (int i = 0; i < v.length; i++) {
      boolean vi = v[i] != 0.0;
      boolean wi = w[i] != 0.0;
      if (vi && wi) {
        intersection++;
      }
      if (vi || wi) {
        union++;
      }
    }

    if (union == 0) {
      return 0.0;
    }

    return (double) intersection / (double) union;
  }
}

