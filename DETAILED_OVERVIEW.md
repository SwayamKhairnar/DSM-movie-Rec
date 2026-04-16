# Discrete Math Movie Recommendation System (Very Detailed Overview)

This document explains, end-to-end, what the project is doing and *why* it matches discrete math concepts.
The implementation is intentionally kept “explainable”: it builds sets/relations/graphs, converts them into matrices, and computes similarity **manually** (no black-box recommendation/ML libraries).

---

## 0) Big Picture: What the system tries to model

We want a recommendation system that is understandable for a college viva using discrete mathematics.
So we represent the movie-rating data in the following layered way:

1. **Sets**
   - `U` = set of users
   - `M` = set of movies
2. **Relation**
   - `R ⊆ U × M` meaning “a user rated/liked a movie”
3. **Graphs**
   - A **bipartite graph** between users and movies using `R`
   - A **weighted movie similarity graph** between movies using similarity weights
4. **Matrices**
   - A user–movie matrix `A` represents the bipartite graph
   - Movie vectors are extracted from columns of `A`
   - A movie–movie similarity matrix `S` represents the weighted similarity graph
5. **Similarity functions**
   - Cosine similarity or Jaccard similarity computed explicitly from vectors
6. **Recommendation rule**
   - Use `S` to find top-5 most similar movies

---

## 1) Files / modules in the project (mapping to the math)

### Data + parsing
- CSV parsing: `src/main/java/com/example/dsm/util/CsvUtil.java`
- Similarity math:
  - `src/main/java/com/example/dsm/util/SimilarityUtil.java`

### Discrete math model + computation
- Main in-memory model + matrices + similarity:
  - `src/main/java/com/example/dsm/service/DatasetService.java`

### REST API layer
- Endpoints:
  - `src/main/java/com/example/dsm/controller/MovieController.java`

### Dataset used by default
- Movies CSV: `src/main/resources/data/movies.csv`
- Ratings CSV: `src/main/resources/data/ratings.csv`

### Optional frontend
- Static UI served from `src/main/resources/static/`

---

## 2) Dataset format and how it becomes a relation `R`

The backend supports two dataset formats (configured by `app.data.datasetType`):

- `csv`: `movies.csv` + `ratings.csv`
- `movielens1m`: MovieLens classic `movies.dat` + `ratings.dat` files

### 2.1 Movies file (movie metadata)

If using CSV (`movies.csv`), each row represents one movie:
- `movieId` (integer)
- `title` (string)
- `genres` (string, for display only in this project)

If using MovieLens 1M (`movies.dat`), each line has:
- `movieId::title::genres`

This movies file is used to build the set `M` of movies.

### 2.2 Ratings file (user ↔ movie relation)

If using CSV (`ratings.csv`), each row represents one rating event:

- `userId`
- `movieId`
- `rating`
- `timestamp` (ignored by the model; used only in real datasets)

For each rating row, we create a pair `(userId, movieId)` and put it into the relation:

**Relation definition:**
`R = { (u, m) ∈ U × M | there exists a rating entry (u,m) }`

So in code terms, every row in `ratings.csv` becomes a `RatingEdge(userId, movieId, rating)`, and the set of all edges is stored in-memory.

If using MovieLens 1M (`ratings.dat`), each line has:
- `userId::movieId::rating::timestamp`

The same discrete math relation `R ⊆ U × M` is formed from these tuples.

### 2.3 What if a `movieId` appears in ratings but not in movies?
For robustness in a demo, if `ratings.csv` references a `movieId` that does not exist in `movies.csv`, the code creates a placeholder movie:
`Unknown Movie (<id>)`.

This ensures the relation `R ⊆ U × M` stays consistent inside the model.

---

## 3) Sets `U` and `M` (discrete math meaning)

After loading both CSV files:

- `U` is built from all distinct `userId` values in `ratings.csv`
- `M` is built from all distinct movie IDs coming from:
  - `movies.csv`
  - and any `movieId` found in `ratings.csv`

So, the project is explicitly treating users and movies as elements of two sets.

---

## 4) From relation `R` to a bipartite graph (Users ↔ Movies)

### 4.1 Bipartite graph definition (conceptual)
We can view `R` as a bipartite graph:

- Left side: users (`U`)
- Right side: movies (`M`)
- There is an edge between `u ∈ U` and `m ∈ M` if `(u,m) ∈ R`

This is exactly what a bipartite graph is: edges only go between the two partitions.

### 4.2 Matrix representation of the bipartite graph
The code builds a matrix `A` called `userMovieMatrix` inside `DatasetService`.

Let:
- `|U| = number of users`
- `|M| = number of movies`

Then:
- `A` has shape `|U| × |M|`
- `A[i][j]` corresponds to the entry for user `u_i` and movie `m_j`

**Two possible meanings for `A[i][j]`:**

1. Binary adjacency (default, explainable for set-based relations):
   - `A[i][j] = 1` if `(u_i, m_j) ∈ R`
   - else `0`
2. Rating-weighted adjacency:
   - `A[i][j] = rating(u_i, m_j)` if a rating exists
   - else `0`

This is controlled by the property:
- `app.matrix.useBinary=true` (default)

Why this matters:
- When `A` is binary, a movie vector literally represents which users “connected” to that movie.
- When `A` stores ratings, similarity becomes a rating-aware similarity.

---

## 5) Movie vectors: extracting “features” from the matrix

### 5.1 Column interpretation
The project treats similarity between movies by comparing their **vectors over users**.

The matrix `A` is `|U| × |M`.

A movie `m_j` corresponds to column `j` of `A`:

- Movie vector `v_{m_j}` is:
  - `v_{m_j}[i] = A[i][j]`
  - i.e., “how movie `m_j` relates to user `u_i`”

In code:
- `movieVectors` is stored as `double[mCount][uCount]`
- and filled as:
  - `movieVectors[movieIndex][userIndex] = userMovieMatrix[userIndex][movieIndex]`

So each movie becomes a vector in `R^{|U|}`.

---

## 6) Similarity functions computed manually (no libraries)

Once we have movie vectors, we compute a similarity matrix between movies.

### 6.1 Movie similarity matrix `S`
The project computes `movieSimilarityMatrix`:

- `S` has shape `|M| × |M|`
- `S[i][j] = similarity(movie_i, movie_j)`

The code computes:
- diagonal: `S[i][i] = 1.0` (each movie is perfectly similar to itself)
- off-diagonal: compute once and mirror because similarity is symmetric

### 6.2 Cosine similarity (explicit formula)
Cosine similarity between two vectors `v` and `w` is:

`cos(v,w) = (v · w) / (||v|| * ||w||)`

Where:
- Dot product: `v · w = Σ_i (v_i * w_i)`
- Norm: `||v|| = sqrt( Σ_i v_i^2 )`

Implementation:
- `SimilarityUtil.cosineSimilarity(v, w)` computes dot and norms using a loop
- if either vector is all zeros (norm = 0), returns `0.0`

**Discrete math viewpoint:**
- Cosine similarity measures “directional alignment” between movies viewed as user-feature vectors.

### 6.3 Jaccard similarity (explicit set formula)
Jaccard similarity needs binary meaning (membership).

It uses:

`J(A,B) = |A ∩ B| / |A ∪ B|`

Implementation detail:
- The code can convert any non-zero value to `1` using `thresholdToBinary`
- Then it computes intersection/union counts

The property controlling metric:
- `app.similarity.metric=cosine` or `jaccard`

---

## 7) How the “movie similarity graph” is formed from `S`

Now interpret `S` as a weighted graph on movies:

- Vertices: movies `M`
- Weighted edge between movie_i and movie_j:
  - weight(movie_i, movie_j) = `S[i][j]`

This is exactly the “Movies ↔ Movies with weights” graph you requested.

The project does not rely on a graph library; it builds it numerically through the matrix `S`.

---

## 8) Recommendation logic (top-K) using the similarity matrix

There are two input modes:

### Mode A: Input is a single movie title
Endpoint:
- `GET /recommend?movieTitle=<title>&k=<k>`

Logic:
1. Find movie ID by exact title match (case-insensitive trim)
2. Get its index in the similarity matrix
3. Take the similarity scores `S[movieIdx][*]`
4. Exclude itself
5. Sort descending and take top `K`

Mathematically:
- Recommendation for movie `m` is “movies with highest similarity weight to `m`”.

### Mode B: Input is a set of selected movies (`POST /select` then `GET /recommend`)
Endpoints:
- `POST /select` stores a selection in memory
- `GET /recommend?k=<k>` uses the stored selection

Request body:
- Either movie titles:
  - `{ "movieTitles": ["...","..."] }`
- Or movie IDs:
  - `{ "movieIds": [1,10] }`

Because there is no authentication and we keep it minimal, the selection is stored in the backend as in-memory state:
- `selectedMovieIds`

#### Scoring formula for candidate movies
Let:
- Selected movies: `S_sel = { s1, s2, ..., sn }`
- Candidate movie: `c` (not in the selected set)

The project scores:

`score(c) = average( similarity(c, s) ) for all s in S_sel`

Since similarity(c,s) is read from `S`, we compute:

`score(c) = ( Σ_{s in S_sel} S[c][s] ) / n`

Then:
- Sort candidates by `score(c)` descending
- Return top `K`

This is an explainable discrete math rule:
- “A movie is recommended if it is similar to the chosen movies on average.”

---

## 9) Determinism and indexing (important for explaining matrices)

Matrices require consistent row/column ordering.

The code:
- collects user IDs and movie IDs into lists
- sorts them (`Collections.sort`)
- builds mapping:
  - `userIdToIndex`
  - `movieIdToIndex`

This means:
- matrix row/column positions correspond to a deterministic order
- it makes it easier to explain on viva:
  “row i corresponds to user id X”

---

## 10) How the REST API matches the math

### `GET /movies`
- Returns list of movies from `movies.csv`
- This lets the user choose titles for the selection set.

### `POST /select`
- Receives a selection list from the user.
- Converts titles -> IDs using exact matching.
- Stores selected IDs in memory.

### `GET /recommend`
- If `movieTitle` is provided:
  - uses Mode A (single movie similarity)
- Otherwise:
  - uses Mode B (selected-set scoring using the weighted similarity matrix)

Response:
- A JSON list of `MovieSimilarity` objects:
  - `{ movieId, title, similarity }`

Note on output field naming:
- For both modes, the returned `similarity` field is the computed score from the similarity matrix.
- In Mode B, it is an *average similarity score*.

---

## 11) Optional frontend flow (how the UI uses the API)

The static UI:

1. Calls `GET /movies` to load movie titles
2. User selects multiple titles in the dropdown/UI
3. On “Get Recommendations”:
   - Sends `POST /select` with `movieTitles: selectedTitles`
   - Then calls `GET /recommend?k=5`
4. Displays results (top-5 titles + scores)

The frontend is intentionally minimal so it doesn’t hide the discrete math logic.

---

## 12) Complexity (quick viva-friendly note)

The project is designed for clarity, not huge-scale performance.

Let:
- `|M|` = number of movies
- `|U|` = number of users

Computing similarity matrix:
- pairs: `O(|M|^2)`
- similarity per pair:
  - cosine: dot product loop over users => `O(|U|)`

So overall:
- `O(|M|^2 * |U|)` for similarity computation

For small datasets (like MovieLens small), this is totally fine for a demo.

---

## 13) Where to look in code while explaining

For a viva, you can connect math concept -> code:

- Sets `U` and `M`, relation `R`: `DatasetService.loadCsv()`
- Build bipartite user–movie matrix `A`: `DatasetService.buildMatrices()`
- Movie vectors as columns: `DatasetService.buildMatrices()` (movieVectors fill)
- Similarity formulas:
  - cosine: `SimilarityUtil.cosineSimilarity()`
  - jaccard: `SimilarityUtil.jaccardSimilarityBinary()`
- Build movie similarity matrix `S`: `DatasetService.computeMovieSimilarityMatrix()`
- Single-movie recommendations: `DatasetService.topKSimilarMoviesByMovieId()`
- Selected-set scoring:
  - `DatasetService.recommendForSelectedMovies()`
- REST endpoints:
  - `MovieController.getMovies()`, `select()`, `recommend()`

---

## 14) Quick “explaining script” (one pass narrative)

If you need a 60–90 second explanation:

1. “We treat users and movies as sets `U` and `M`.”
2. “From ratings, we create a relation `R ⊆ U×M`.”
3. “We represent this bipartite relation using a user–movie adjacency matrix `A`.”
4. “Each movie becomes a vector by taking a column of `A`.”
5. “We compute similarity between movie vectors using cosine (or Jaccard) with the explicit formulas.”
6. “This builds a weighted movie graph represented by a similarity matrix `S`.”
7. “For recommendations, we either pick top `K` movies similar to one movie, or we score each candidate by the average similarity to the selected movies.”

---

## 15) Notes / limitations (honest viva points)

- Selection is stored **in memory**; restarting the server clears selection.
- Title matching is “exact string match ignoring case and trimming”, not fuzzy matching.
- For large datasets, building the full `S` matrix is expensive; this project is meant for explainability and small demos.

