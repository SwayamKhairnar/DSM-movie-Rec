package com.example.dsm.model;

public class Movie {
  private final int movieId;
  private final String title;
  private final String genres;

  public Movie(int movieId, String title, String genres) {
    this.movieId = movieId;
    this.title = title;
    this.genres = genres;
  }

  public int getMovieId() {
    return movieId;
  }

  public String getTitle() {
    return title;
  }

  public String getGenres() {
    return genres;
  }
}

