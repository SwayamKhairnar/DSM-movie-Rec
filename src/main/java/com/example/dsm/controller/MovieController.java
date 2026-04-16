package com.example.dsm.controller;

import com.example.dsm.model.Movie;
import com.example.dsm.model.MovieSimilarity;
import com.example.dsm.service.DatasetService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping
public class MovieController {
  private final DatasetService datasetService;

  public MovieController(DatasetService datasetService) {
    this.datasetService = datasetService;
  }

  @GetMapping("/movies")
  public List<Movie> getMovies() {
    return datasetService.getAllMovies();
  }

  @GetMapping("/recommend")
  public List<MovieSimilarity> recommend(
      @RequestParam(value = "movieTitle", required = false) String movieTitle,
      @RequestParam(value = "k", defaultValue = "5") int k
  ) {
    if (movieTitle != null && !movieTitle.trim().isEmpty()) {
      return datasetService.topKSimilarMoviesByTitle(movieTitle, k);
    }
    return datasetService.recommendForSelectedMovies(k);
  }

  @PostMapping("/select")
  public Map<String, Integer> select(@RequestBody SelectRequest req) {
    List<Integer> selectedMovieIds = new ArrayList<>();

    if (req != null && req.movieIds != null && !req.movieIds.isEmpty()) {
      selectedMovieIds = req.movieIds;
    } else if (req != null && req.movieTitles != null && !req.movieTitles.isEmpty()) {
      for (String title : req.movieTitles) {
        if (title == null || title.trim().isEmpty()) continue;
        Movie movie = datasetService.getMovieByExactTitle(title);
        if (movie == null) {
          throw new BadRequestException("Unknown movie title: " + title);
        }
        selectedMovieIds.add(movie.getMovieId());
      }
    } else {
      throw new BadRequestException("Provide either movieIds or movieTitles");
    }

    if (selectedMovieIds.isEmpty()) {
      throw new BadRequestException("No valid movies found in request");
    }

    datasetService.setSelectedMovieIds(selectedMovieIds);

    Map<String, Integer> out = new HashMap<>();
    out.put("selectedCount", selectedMovieIds.size());
    return out;
  }

  public static class SelectRequest {
    // Input option 1: user sends movie IDs directly.
    public List<Integer> movieIds;
    // Input option 2: user sends movie titles, we resolve them to IDs.
    public List<String> movieTitles;
  }

  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public static class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
      super(message);
    }
  }
}

