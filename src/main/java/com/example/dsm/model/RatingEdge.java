package com.example.dsm.model;

import java.util.Objects;

public class RatingEdge {
  private final int userId;
  private final int movieId;
  private final double rating;

  public RatingEdge(int userId, int movieId, double rating) {
    this.userId = userId;
    this.movieId = movieId;
    this.rating = rating;
  }

  public int getUserId() {
    return userId;
  }

  public int getMovieId() {
    return movieId;
  }

  public double getRating() {
    return rating;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof RatingEdge)) return false;
    RatingEdge that = (RatingEdge) o;
    return userId == that.userId && movieId == that.movieId;
  }

  @Override
  public int hashCode() {
    return Objects.hash(userId, movieId);
  }
}

