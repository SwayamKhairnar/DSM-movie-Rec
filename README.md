# Discrete Math Movie Recommendation (Spring Boot)

This project is a **discrete-math-first** movie recommendation system for a college viva.
It explicitly demonstrates:
`sets`, `relations`, `bipartite/weighted graphs`, `matrices`, and `similarity functions`.

## What the system does

### 1) Load dataset (CSV -> in-memory)
The backend reads:
- `movies.csv` -> builds the set `M` of movies
- `ratings.csv` -> builds the set `U` of users and the relation `R ⊆ U × M`

The included demo dataset is located at:
- `src/main/resources/data/movies.csv`
- `src/main/resources/data/ratings.csv`

### 2) Build the discrete math model

#### Sets
- `U` = set of users (from `ratings.csv`)
- `M` = set of movies (from `movies.csv` + any referenced IDs)

#### Relation
- `R ⊆ U × M` contains pairs `(u, m)` when the user `u` has a rating entry for movie `m`.

#### Bipartite graph (Users ↔ Movies)
- The bipartite graph is represented by the **user-movie matrix**
  `A` where:
  - `A[i][j] = 1` if `(u_i, m_j) ∈ R`  (default `app.matrix.useBinary=true`)
  - or `A[i][j] = rating` if you disable binary mode.

#### Movie vectors (columns of the matrix)
- A movie vector is a **column of `A`**:
  - `v_m[i] = A[i][movieIndex(m)]`

#### Weighted movie similarity graph (Movies ↔ Movies)
- Once we compute similarity between movie vectors, we get a weighted graph where:
  - weight(movie_i, movie_j) = similarity(movie_i, movie_j)

This is stored as the **movie-movie similarity matrix** `S`.

### 3) Similarity function (manual, no ML libraries)

Two options are provided:

#### Cosine similarity
Used when `app.similarity.metric=cosine`.

```
cos(v, w) = (v · w) / (||v|| * ||w||)
v · w = Σ_i (v_i * w_i)
||v|| = sqrt(Σ_i v_i^2)
```

#### Jaccard similarity (binary)
Used when `app.similarity.metric=jaccard`.

```
J(A, B) = |A ∩ B| / |A ∪ B|
```

### 4) Recommendation logic

The API returns top-`K` similar movies by sorting similarity scores:

- If the input is a single movie (`movieTitle`), we directly use the similarity matrix row.
- If the input is a set of selected movies (from `POST /select`),
  we score each candidate movie `c` by:

`score(c) = average( similarity(c, s) )` over all selected movies `s`.

Then we return the top 5 by descending score.

## REST API

### `GET /movies`
Returns all movies in the dataset.

### `POST /select`
Stores user selection **in memory** (demo mode, no authentication).

Request body (choose one):
```json
{"movieTitles": ["Toy Story (1995)", "GoldenEye (1995)"]}
```
or
```json
{"movieIds": [1, 10]}
```

### `GET /recommend`
Returns recommendations.

Use either:
- `GET /recommend?movieTitle=Toy%20Story%20(1995)&k=5` (single movie)
- `GET /recommend?k=5` (based on last `POST /select`)

## How to run

1. Build & start:
```bash
mvn -DskipTests spring-boot:run
```
2. Endpoints:
- `http://localhost:8080/movies`
- `http://localhost:8080/recommend`

### Quick test (PowerShell)
```powershell
Invoke-RestMethod -Uri "http://localhost:8080/movies" -Method GET

$body = @{ movieTitles = @("Toy Story (1995)","GoldenEye (1995)") } | ConvertTo-Json -Compress
Invoke-RestMethod -Uri "http://localhost:8080/select" -Method POST -ContentType "application/json" -Body $body

Invoke-RestMethod -Uri "http://localhost:8080/recommend?k=5" -Method GET
```

## Configuration (optional)

Edit `src/main/resources/application.properties`:
- `app.data.datasetType` = `csv` or `movielens1m`
- `app.similarity.metric` = `cosine` or `jaccard`
- `app.matrix.useBinary` = `true` or `false`
- If `app.data.datasetType=movielens1m`:
  - set `app.data.movielensPath` to a local folder that contains `movies.dat` and `ratings.dat`
  - `ratings.dat` format is MovieLens: `userId::movieId::rating::timestamp`

Note: for MovieLens 1M we set `app.data.computeSimilarityOnStartup=false` by default, and similarities are computed lazily to keep startup time reasonable.

## Frontend (optional)

Spring Boot serves static files from `src/main/resources/static/`.
Open `http://localhost:8080/` to use a minimal HTML/JS page that:
- loads the movie list from `GET /movies`
- lets the user select multiple movies
- sends the selection via `POST /select`
- shows top-5 results from `GET /recommend`

## Project structure
Kept minimal for explainability:
- `controller/` (REST endpoints)
- `service/` (dataset -> matrices -> recommendation scoring)
- `model/` (Movie, MovieSimilarity, RatingEdge)
- `util/` (CSV parsing, similarity math)
- `data/` (CSV files under resources)

