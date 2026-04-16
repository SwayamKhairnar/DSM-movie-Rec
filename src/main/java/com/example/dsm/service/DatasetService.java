package com.example.dsm.service;

import com.example.dsm.model.Movie;
import com.example.dsm.model.MovieSimilarity;
import com.example.dsm.model.RatingEdge;
import com.example.dsm.util.CsvUtil;
import com.example.dsm.util.SimilarityUtil;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

@Service
public class DatasetService {
  private final Map<Integer, Movie> moviesById = new HashMap<>();

  // Sets: U = Users, M = Movies
  private final Set<Integer> U = new LinkedHashSet<>();
  private final Set<Integer> M = new LinkedHashSet<>();

  // Relation: R ⊆ U × M, formed by ratings edges (userId, movieId)
  // Note: for MovieLens "1M" we avoid storing all RatingEdge objects to keep memory low.
  private final Set<RatingEdge> R = new LinkedHashSet<>();

  // Index mappings so we can build arrays/matrices
  private final List<Integer> userIndexToId = new ArrayList<>();
  private final List<Integer> movieIndexToId = new ArrayList<>();
  private final Map<Integer, Integer> userIdToIndex = new HashMap<>();
  private final Map<Integer, Integer> movieIdToIndex = new HashMap<>();

  // Matrix representation of the bipartite graph:
  // Movie vectors are the columns of the user-movie matrix A.
  // A is conceptually |U| x |M|.
  //
  // We store movieVectors[movieIndex][userIndex] = A[userIndex][movieIndex]
  // directly (without keeping the full A in memory) to support larger datasets.
  private double[][] movieVectors;

  // Movie-movie similarity matrix computed from movie vectors
  private double[][] movieSimilarityMatrix;

  // In-memory "user selection" state for /select + /recommend (no auth; simple demo).
  private final Object selectionLock = new Object();
  private List<Integer> selectedMovieIds = new ArrayList<>();

  @Value("${app.matrix.useBinary:true}")
  private boolean useBinary;

  @Value("${app.similarity.metric:cosine}")
  private String similarityMetric;

  @Value("${app.data.moviesCsv:movies.csv}")
  private String moviesCsv;

  @Value("${app.data.ratingsCsv:ratings.csv}")
  private String ratingsCsv;

  @Value("${app.data.computeSimilarityOnStartup:true}")
  private boolean computeSimilarityOnStartup;

  @Value("${app.data.datasetType:csv}")
  private String datasetType;

  // For MovieLens 1M: folder containing movies.dat + ratings.dat
  @Value("${app.data.movielensPath:}")
  private String movielensPath;

  @PostConstruct
  public void init() throws IOException {
    if ("movielens1m".equalsIgnoreCase(datasetType)) {
      loadMovieLens1mPass1();
    } else {
      loadCsv();
    }
    buildMatrices();
    if (computeSimilarityOnStartup) {
      computeMovieSimilarityMatrix();
    }
  }

  private void loadCsv() throws IOException {
    moviesById.clear();
    U.clear();
    M.clear();
    R.clear();
    userIndexToId.clear();
    movieIndexToId.clear();
    userIdToIndex.clear();
    movieIdToIndex.clear();

    // ---- Load movies.csv -> builds set M (movies) ----
    String moviesPath = "data/" + moviesCsv;
    try (BufferedReader br = new BufferedReader(
        new InputStreamReader(new ClassPathResource(moviesPath).getInputStream(), StandardCharsets.UTF_8))) {
      String line = br.readLine(); // header
      while ((line = br.readLine()) != null) {
        line = line.trim();
        if (line.isEmpty()) continue;

        List<String> fields = CsvUtil.splitCsvLine(line);
        if (fields.size() < 2) continue;

        int movieId = Integer.parseInt(fields.get(0));
        String title = fields.get(1);
        String genres = fields.size() >= 3 ? fields.get(2) : "";

        moviesById.put(movieId, new Movie(movieId, title, genres));
        M.add(movieId);
      }
    }

    // ---- Load ratings.csv -> builds sets U and M and relation R ----
    String ratingsPath = "data/" + ratingsCsv;
    try (BufferedReader br = new BufferedReader(
        new InputStreamReader(new ClassPathResource(ratingsPath).getInputStream(), StandardCharsets.UTF_8))) {
      br.readLine(); // header
      String line;
      while ((line = br.readLine()) != null) {
        line = line.trim();
        if (line.isEmpty()) continue;

        List<String> fields = CsvUtil.splitCsvLine(line);
        if (fields.size() < 3) continue;

        int userId = Integer.parseInt(fields.get(0));
        int movieId = Integer.parseInt(fields.get(1));
        double rating = Double.parseDouble(fields.get(2));
        // fields.get(3) could be timestamp; we ignore it.

        U.add(userId);
        M.add(movieId);
        R.add(new RatingEdge(userId, movieId, rating));
      }
    }

    // If ratings reference movies not present in movies.csv, create placeholder movies.
    for (int movieId : M) {
      if (!moviesById.containsKey(movieId)) {
        moviesById.put(movieId, new Movie(movieId, "Unknown Movie (" + movieId + ")", ""));
      }
    }
  }

  /**
   * MovieLens loader pass 1:
   * - parse movies.dat to build set M and movie metadata
   * - parse ratings.dat to build set U and set M
   *
   * We intentionally do NOT store all (userId,movieId,rating) rows as RatingEdge objects.
   * For the 1M dataset, that would create ~1,000,000 objects and blow memory.
   *
   * Movie vectors are filled in pass 2 inside buildMatrices().
   */
  private void loadMovieLens1mPass1() throws IOException {
    moviesById.clear();
    U.clear();
    M.clear();
    R.clear();
    userIndexToId.clear();
    movieIndexToId.clear();
    userIdToIndex.clear();
    movieIdToIndex.clear();

    if (movielensPath == null || movielensPath.trim().isEmpty()) {
      throw new IllegalStateException("app.data.movielensPath must be set when datasetType=movielens1m");
    }

    Path moviesFile = Paths.get(movielensPath, "movies.dat");
    Path ratingsFile = Paths.get(movielensPath, "ratings.dat");

    // ---- movies.dat: movieId::title::genres ----
    // MovieLens classic files are typically ISO-8859-1, not UTF-8.
    try (BufferedReader br =
        Files.newBufferedReader(moviesFile, StandardCharsets.ISO_8859_1)) {
      String line;
      while ((line = br.readLine()) != null) {
        line = line.trim();
        if (line.isEmpty()) continue;

        int first = line.indexOf("::");
        if (first < 0) continue;
        int second = line.indexOf("::", first + 2);
        if (second < 0) continue;

        int movieId = Integer.parseInt(line.substring(0, first));
        String title = line.substring(first + 2, second);
        String genres = line.substring(second + 2);

        moviesById.put(movieId, new Movie(movieId, title, genres));
        M.add(movieId);
      }
    }

    // ---- ratings.dat: userId::movieId::rating::timestamp ----
    try (BufferedReader br =
        Files.newBufferedReader(ratingsFile, StandardCharsets.ISO_8859_1)) {
      String line;
      while ((line = br.readLine()) != null) {
        line = line.trim();
        if (line.isEmpty()) continue;

        int first = line.indexOf("::");
        if (first < 0) continue;
        int second = line.indexOf("::", first + 2);
        if (second < 0) continue;
        int third = line.indexOf("::", second + 2);
        if (third < 0) continue;

        int userId = Integer.parseInt(line.substring(0, first));
        int movieId = Integer.parseInt(line.substring(first + 2, second));

        // double rating = Double.parseDouble(line.substring(second + 2, third)); // parsed in pass 2
        // String timestamp = line.substring(third + 2); // ignored

        U.add(userId);
        M.add(movieId);
      }
    }

    // If ratings reference movies not present in movies.dat, create placeholder movies.
    for (int movieId : M) {
      if (!moviesById.containsKey(movieId)) {
        moviesById.put(movieId, new Movie(movieId, "Unknown Movie (" + movieId + ")", ""));
      }
    }
  }

  private void buildMatrices() throws IOException {
    // Sort IDs to keep matrix order deterministic (important for explanation/debugging).
    userIndexToId.clear();
    movieIndexToId.clear();
    userIndexToId.addAll(U);
    movieIndexToId.addAll(M);
    Collections.sort(userIndexToId);
    Collections.sort(movieIndexToId);

    userIdToIndex.clear();
    movieIdToIndex.clear();
    for (int i = 0; i < userIndexToId.size(); i++) {
      userIdToIndex.put(userIndexToId.get(i), i);
    }
    for (int j = 0; j < movieIndexToId.size(); j++) {
      movieIdToIndex.put(movieIndexToId.get(j), j);
    }

    int uCount = userIndexToId.size();
    int mCount = movieIndexToId.size();
    movieVectors = new double[mCount][uCount];

    // Fill movie vectors directly:
    // movieVectors[movieIndex][userIndex] = (u_i,m_j) ∈ R ? (1 or rating) : 0
    if ("movielens1m".equalsIgnoreCase(datasetType)) {
      fillMovieVectorsFromMovielensRatings();
    } else {
      for (RatingEdge edge : R) {
        Integer userIdx = userIdToIndex.get(edge.getUserId());
        Integer movieIdx = movieIdToIndex.get(edge.getMovieId());
        if (userIdx == null || movieIdx == null) continue;
        movieVectors[movieIdx][userIdx] = useBinary ? 1.0 : edge.getRating();
      }
    }
  }

  /**
   * MovieLens "pass 2" used by buildMatrices:
   * fills movieVectors[movieIndex][userIndex] from ratings.dat.
   */
  private void fillMovieVectorsFromMovielensRatings() throws IOException {
    if (movielensPath == null || movielensPath.trim().isEmpty()) {
      throw new IllegalStateException("app.data.movielensPath must be set when datasetType=movielens1m");
    }

    Path ratingsFile = Paths.get(movielensPath, "ratings.dat");
    try (BufferedReader br =
        Files.newBufferedReader(ratingsFile, StandardCharsets.ISO_8859_1)) {
      String line;
      while ((line = br.readLine()) != null) {
        line = line.trim();
        if (line.isEmpty()) continue;

        int first = line.indexOf("::");
        if (first < 0) continue;
        int second = line.indexOf("::", first + 2);
        if (second < 0) continue;
        int third = line.indexOf("::", second + 2);
        if (third < 0) continue;

        int userId = Integer.parseInt(line.substring(0, first));
        int movieId = Integer.parseInt(line.substring(first + 2, second));
        double rating = Double.parseDouble(line.substring(second + 2, third));

        Integer userIdx = userIdToIndex.get(userId);
        Integer movieIdx = movieIdToIndex.get(movieId);
        if (userIdx == null || movieIdx == null) continue;

        movieVectors[movieIdx][userIdx] = useBinary ? 1.0 : rating;
      }
    }
  }

  private void computeMovieSimilarityMatrix() {
    int mCount = movieVectors.length;
    movieSimilarityMatrix = new double[mCount][mCount];

    for (int i = 0; i < mCount; i++) {
      movieSimilarityMatrix[i][i] = 1.0;
      for (int j = i + 1; j < mCount; j++) {
        double sim = computeSimilarityBetweenVectors(movieVectors[i], movieVectors[j]);
        movieSimilarityMatrix[i][j] = sim;
        movieSimilarityMatrix[j][i] = sim;
      }
    }
  }

  private double computeSimilarityBetweenVectors(double[] v, double[] w) {
    if ("jaccard".equalsIgnoreCase(similarityMetric)) {
      // Jaccard expects binary meaning: treat any non-zero as 1.
      return SimilarityUtil.jaccardSimilarityBinary(thresholdToBinary(v), thresholdToBinary(w));
    }
    // Default: cosine.
    return SimilarityUtil.cosineSimilarity(v, w);
  }

  private double[] thresholdToBinary(double[] vec) {
    double[] out = new double[vec.length];
    for (int i = 0; i < vec.length; i++) {
      out[i] = vec[i] != 0.0 ? 1.0 : 0.0;
    }
    return out;
  }

  private double similarityBetweenMovieIndices(int movieIdxA, int movieIdxB) {
    if (movieSimilarityMatrix != null) {
      return movieSimilarityMatrix[movieIdxA][movieIdxB];
    }
    // Lazily compute similarity for large datasets (e.g., MovieLens 1M).
    return computeSimilarityBetweenVectors(movieVectors[movieIdxA], movieVectors[movieIdxB]);
  }

  public List<Movie> getAllMovies() {
    List<Movie> out = new ArrayList<>(moviesById.values());
    out.sort(Comparator.comparing(Movie::getMovieId));
    return out;
  }

  public Movie getMovieByExactTitle(String title) {
    if (title == null) return null;
    for (Movie m : moviesById.values()) {
      if (m.getTitle().equalsIgnoreCase(title.trim())) {
        return m;
      }
    }
    return null;
  }

  public List<MovieSimilarity> topKSimilarMoviesByMovieId(int movieId, int k) {
    if (movieVectors == null) {
      throw new IllegalStateException("Movie vectors not built yet");
    }

    Integer movieIdx = movieIdToIndex.get(movieId);
    if (movieIdx == null) {
      throw new IllegalArgumentException("Unknown movieId: " + movieId);
    }

    List<MovieSimilarity> sims = new ArrayList<>();
    int mCount = movieVectors.length;

    for (int otherIdx = 0; otherIdx < mCount; otherIdx++) {
      if (otherIdx == movieIdx) continue;
      double sim = similarityBetweenMovieIndices(movieIdx, otherIdx);
      int otherMovieId = movieIndexToId.get(otherIdx);
      Movie otherMovie = moviesById.get(otherMovieId);
      sims.add(new MovieSimilarity(otherMovieId, otherMovie.getTitle(), sim));
    }

    sims.sort(Comparator.comparingDouble(MovieSimilarity::getSimilarity).reversed());
    if (k < sims.size()) {
      return sims.subList(0, k);
    }
    return sims;
  }

  public int getUserCount() {
    return U.size();
  }

  public int getMovieCount() {
    return M.size();
  }

  public void setSelectedMovieIds(List<Integer> movieIds) {
    List<Integer> cleaned = new ArrayList<>();
    if (movieIds != null) {
      for (Integer id : movieIds) {
        if (id == null) continue;
        // Keep only movies we actually know about (so recommendations don't break).
        if (movieIdToIndex.containsKey(id) && !cleaned.contains(id)) {
          cleaned.add(id);
        }
      }
    }

    synchronized (selectionLock) {
      selectedMovieIds = cleaned;
    }
  }

  /**
   * Recommendation from the selected-set using the movie-movie similarity graph.
   *
   * We already computed a weighted graph on movies:
   *   weight(movie_i, movie_j) = similarity(movie_i, movie_j)
   *
   * For a candidate movie c (not in the selection), we compute:
   *   score(c) = average( weight(c, s) ) over all selected movies s
   * Then we take the top-K movies by descending score.
   */
  public List<MovieSimilarity> recommendForSelectedMovies(int k) {
    if (movieVectors == null) {
      throw new IllegalStateException("Movie vectors not built yet");
    }

    List<Integer> selectionSnapshot;
    synchronized (selectionLock) {
      selectionSnapshot = new ArrayList<>(selectedMovieIds);
    }

    if (selectionSnapshot.isEmpty()) {
      throw new IllegalStateException("No movies selected. Call POST /select first.");
    }

    Set<Integer> selectedMovieIdSet = new HashSet<>(selectionSnapshot);

    List<Integer> selectedMovieIndexes = new ArrayList<>();
    for (Integer selectedMovieId : selectionSnapshot) {
      Integer idx = movieIdToIndex.get(selectedMovieId);
      if (idx != null) {
        selectedMovieIndexes.add(idx);
      }
    }

    if (selectedMovieIndexes.isEmpty()) {
      throw new IllegalStateException("Selected movies are not available in the dataset");
    }

    List<MovieSimilarity> scored = new ArrayList<>();
    for (Map.Entry<Integer, Movie> entry : moviesById.entrySet()) {
      int candidateMovieId = entry.getKey();
      if (selectedMovieIdSet.contains(candidateMovieId)) continue;

      int candidateIdx = Objects.requireNonNull(movieIdToIndex.get(candidateMovieId));

      double scoreSum = 0.0;
      for (int selectedIdx : selectedMovieIndexes) {
        scoreSum += similarityBetweenMovieIndices(candidateIdx, selectedIdx);
      }

      double scoreAvg = scoreSum / (double) selectedMovieIndexes.size();
      scored.add(new MovieSimilarity(candidateMovieId, entry.getValue().getTitle(), scoreAvg));
    }

    scored.sort(Comparator.comparingDouble(MovieSimilarity::getSimilarity).reversed());
    if (k < scored.size()) {
      return scored.subList(0, k);
    }
    return scored;
  }

  // Helper for the next step (API): recommendation using movie title input.
  public List<MovieSimilarity> topKSimilarMoviesByTitle(String movieTitle, int k) {
    Movie movie = getMovieByExactTitle(movieTitle);
    if (movie == null) {
      throw new IllegalArgumentException("Movie not found with exact title: " + movieTitle);
    }
    return topKSimilarMoviesByMovieId(movie.getMovieId(), k);
  }
}

