package com.interviewbank.draw.service;

import com.interviewbank.draw.service.DrawWarning.Type;
import com.interviewbank.question.Difficulty;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * The draw algorithm of api.md §6 (FR-016, FR-017, FR-018), without I/O:
 * <ol>
 * <li>The set is split equally between the categories that have candidates; the remainder goes to categories
 * chosen at random.</li>
 * <li>With a difficulty distribution, the categories and the difficulty levels are matched together as a flow
 * network (category → difficulty), so the distribution holds for the whole set whenever the bank allows it.</li>
 * <li>Places a category cannot fill go to the other categories, again split equally; places a difficulty level
 * cannot fill then go to the other levels. What still cannot be filled makes the set shorter, with warnings.</li>
 * <li>Questions are sampled from each category and level, and the set is shuffled.</li>
 * </ol>
 * All randomness comes from one {@code new Random(seed)}, and candidates and categories are sorted by id first,
 * so the same seed and the same bank always give the same set in the same order (research.md §4).
 */
public final class DrawStrategy {

    private static final int UNBOUNDED = Integer.MAX_VALUE / 4;

    /** A question that may be drawn. */
    public record Candidate(long id, long categoryId, Difficulty difficulty) {
    }

    /**
     * What to draw. {@code reportEmptyCategories} is set when the categories were chosen explicitly, so a chosen
     * category without questions is reported; {@code difficultyDistribution} (may be {@code null}) sums up to
     * {@code totalCount}.
     */
    public record Spec(List<Long> categoryIds, boolean reportEmptyCategories, int totalCount,
            @Nullable Map<Difficulty, Integer> difficultyDistribution, long seed) {
    }

    /** The drawn question ids in the order of the set, and the warnings. */
    public record Result(List<Long> questionIds, List<DrawWarning> warnings) {
    }

    public Result draw(List<Candidate> candidates, Spec spec) {
        return new Draw(candidates, spec).run();
    }

    /** State of one draw: candidates grouped in cells by category (row) and difficulty column. */
    private static final class Draw {

        private final Spec spec;
        private final Random random;
        private final List<Long> categories;
        private final boolean byDifficulty;
        private final int columns;
        private final List<List<List<Long>>> cells = new ArrayList<>();
        private final int[][] available;
        private final int[][] allocated;
        private final int[] targets;
        private final int[] shares;

        Draw(List<Candidate> candidates, Spec spec) {
            this.spec = spec;
            this.random = new Random(spec.seed());
            this.categories = spec.categoryIds().stream().distinct().sorted().toList();
            this.byDifficulty = spec.difficultyDistribution() != null;
            this.columns = byDifficulty ? Difficulty.values().length : 1;
            this.available = new int[categories.size()][columns];
            this.allocated = new int[categories.size()][columns];
            this.shares = new int[categories.size()];
            this.targets = byDifficulty ? distributionTargets(spec.difficultyDistribution()) : new int[]{spec.totalCount()};

            Map<Long, Integer> rowOf = new HashMap<>();
            for (int row = 0; row < categories.size(); row++) {
                rowOf.put(categories.get(row), row);
                List<List<Long>> rowCells = new ArrayList<>();
                for (int column = 0; column < columns; column++) {
                    rowCells.add(new ArrayList<>());
                }
                cells.add(rowCells);
            }
            candidates.stream().sorted(Comparator.comparingLong(Candidate::id)).forEach(candidate -> {
                Integer row = rowOf.get(candidate.categoryId());
                if (row != null) {
                    int column = byDifficulty ? candidate.difficulty().ordinal() : 0;
                    cells.get(row).get(column).add(candidate.id());
                    available[row][column]++;
                }
            });
        }

        Result run() {
            List<Integer> withCandidates = IntStream.range(0, categories.size())
                    .filter(row -> sum(available[row]) > 0).boxed().toList();
            int[] firstShares = split(spec.totalCount(), withCandidates);
            System.arraycopy(firstShares, 0, shares, 0, shares.length);
            allocate(firstShares, remainingOf(targets));

            fillGaps(targets);
            if (byDifficulty) {
                int[] unbounded = new int[columns];
                Arrays.fill(unbounded, UNBOUNDED);
                fillGaps(unbounded);
            }
            return new Result(sample(), warnings());
        }

        /** Gives the places still missing to the categories that can take more, split equally, until none can. */
        private void fillGaps(int[] columnTargets) {
            while (allocatedTotal() < spec.totalCount()) {
                int[] columnRemaining = remainingOf(columnTargets);
                List<Integer> eligible = IntStream.range(0, categories.size())
                        .filter(row -> canTakeMore(row, columnRemaining)).boxed().toList();
                if (eligible.isEmpty()
                        || allocate(split(spec.totalCount() - allocatedTotal(), eligible), columnRemaining) == 0) {
                    return;
                }
            }
        }

        private boolean canTakeMore(int row, int[] columnRemaining) {
            for (int column = 0; column < columns; column++) {
                if (columnRemaining[column] > 0 && available[row][column] > allocated[row][column]) {
                    return true;
                }
            }
            return false;
        }

        /** {@code places} split equally between {@code rows}; the remainder goes to rows chosen at random. */
        private int[] split(int places, List<Integer> rows) {
            int[] result = new int[categories.size()];
            if (rows.isEmpty()) {
                return result;
            }
            List<Integer> lucky = new ArrayList<>(rows);
            Collections.shuffle(lucky, random);
            for (int i = 0; i < lucky.size(); i++) {
                result[lucky.get(i)] = places / rows.size() + (i < places % rows.size() ? 1 : 0);
            }
            return result;
        }

        /**
         * Maximum flow source → category (its share) → difficulty column (free candidates of that cell) → sink
         * (what the column may still take); the flow of each cell is added to {@link #allocated}. Categories and
         * columns are visited in a random order, so equal choices are not always made the same way.
         */
        private int allocate(int[] rowShares, int[] columnRemaining) {
            int rows = categories.size();
            int source = 0;
            int sink = rows + columns + 1;
            int[][] capacity = new int[sink + 1][sink + 1];
            for (int row = 0; row < rows; row++) {
                capacity[source][1 + row] = rowShares[row];
                for (int column = 0; column < columns; column++) {
                    capacity[1 + row][1 + rows + column] = available[row][column] - allocated[row][column];
                }
            }
            for (int column = 0; column < columns; column++) {
                capacity[1 + rows + column][sink] = Math.max(0, columnRemaining[column]);
            }
            int[][] residual = new int[sink + 1][];
            for (int node = 0; node <= sink; node++) {
                residual[node] = capacity[node].clone();
            }
            List<Integer> order = visitOrder(rows, sink);

            int total = 0;
            int pushed;
            do {
                pushed = augment(residual, order, source, sink, Integer.MAX_VALUE, new boolean[sink + 1]);
                total += pushed;
            } while (pushed > 0);

            for (int row = 0; row < rows; row++) {
                for (int column = 0; column < columns; column++) {
                    int from = 1 + row;
                    int to = 1 + rows + column;
                    allocated[row][column] += capacity[from][to] - residual[from][to];
                }
            }
            return total;
        }

        private List<Integer> visitOrder(int rows, int sink) {
            List<Integer> categoryNodes = new ArrayList<>(IntStream.rangeClosed(1, rows).boxed().toList());
            List<Integer> columnNodes = new ArrayList<>(IntStream.range(rows + 1, sink).boxed().toList());
            Collections.shuffle(categoryNodes, random);
            Collections.shuffle(columnNodes, random);
            List<Integer> order = new ArrayList<>(categoryNodes);
            order.addAll(columnNodes);
            order.add(sink);
            return order;
        }

        /** One augmenting path found by depth-first search; returns the flow pushed along it. */
        private static int augment(int[][] residual, List<Integer> order, int node, int sink, int limit,
                boolean[] visited) {
            if (node == sink) {
                return limit;
            }
            visited[node] = true;
            for (int next : order) {
                if (!visited[next] && residual[node][next] > 0) {
                    int pushed = augment(residual, order, next, sink, Math.min(limit, residual[node][next]), visited);
                    if (pushed > 0) {
                        residual[node][next] -= pushed;
                        residual[next][node] += pushed;
                        return pushed;
                    }
                }
            }
            return 0;
        }

        /** Takes the allocated number of questions from every cell at random, then shuffles the whole set. */
        private List<Long> sample() {
            List<Long> picked = new ArrayList<>();
            for (int row = 0; row < categories.size(); row++) {
                for (int column = 0; column < columns; column++) {
                    if (allocated[row][column] > 0) {
                        List<Long> cell = new ArrayList<>(cells.get(row).get(column));
                        Collections.shuffle(cell, random);
                        picked.addAll(cell.subList(0, allocated[row][column]));
                    }
                }
            }
            Collections.shuffle(picked, random);
            return List.copyOf(picked);
        }

        private List<DrawWarning> warnings() {
            List<DrawWarning> warnings = new ArrayList<>();
            for (int row = 0; row < categories.size(); row++) {
                int drawn = sum(allocated[row]);
                if (sum(available[row]) == 0) {
                    if (spec.reportEmptyCategories()) {
                        warnings.add(new DrawWarning(Type.CATEGORY_EMPTY, categories.get(row), null, 0, 0));
                    }
                } else if (drawn < shares[row]) {
                    warnings.add(new DrawWarning(Type.CATEGORY_SHORT, categories.get(row), null, drawn, shares[row]));
                }
            }
            if (byDifficulty) {
                for (Difficulty difficulty : Difficulty.values()) {
                    int drawn = columnTotal(difficulty.ordinal());
                    if (drawn < targets[difficulty.ordinal()]) {
                        warnings.add(new DrawWarning(Type.DIFFICULTY_SHORT, null, difficulty, drawn,
                                targets[difficulty.ordinal()]));
                    }
                }
            }
            if (allocatedTotal() < spec.totalCount()) {
                // the most important warning comes first; the others say where questions were missing
                warnings.addFirst(new DrawWarning(Type.SET_SHORT, null, null, allocatedTotal(), spec.totalCount()));
            }
            return List.copyOf(warnings);
        }

        private int[] remainingOf(int[] columnTargets) {
            int[] remaining = new int[columns];
            for (int column = 0; column < columns; column++) {
                remaining[column] = columnTargets[column] - columnTotal(column);
            }
            return remaining;
        }

        private int columnTotal(int column) {
            int total = 0;
            for (int[] row : allocated) {
                total += row[column];
            }
            return total;
        }

        private int allocatedTotal() {
            int total = 0;
            for (int[] row : allocated) {
                total += sum(row);
            }
            return total;
        }

        private static int sum(int[] values) {
            int total = 0;
            for (int value : values) {
                total += value;
            }
            return total;
        }

        private static int[] distributionTargets(Map<Difficulty, Integer> distribution) {
            int[] result = new int[Difficulty.values().length];
            distribution.forEach((difficulty, count) -> result[difficulty.ordinal()] = count == null ? 0 : count);
            return result;
        }
    }
}
