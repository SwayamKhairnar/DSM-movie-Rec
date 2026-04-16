package com.example.dsm.model;

public class MovieSimilarity {
  private final int movieId;
  private final String title;
  private final double similarity;

  public MovieSimilarity(int movieId, String title, double similarity) {
    this.movieId = movieId;
    this.title = title;
    this.similarity = similarity;
  }

  public int getMovieId() {
    return movieId;
  }

  public String getTitle() {
    return title;
  }

  public double getSimilarity() {
    return similarity;
  }
}

