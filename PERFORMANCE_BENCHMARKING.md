# Performance Benchmarking

The performance benchmarks of Integrated Storage are game tests,
which only do actual work when the `PERFORMANCE_BENCHMARK_ENABLED` environment variable is `true`.
They run on every push and pull request, see [Integration with CI/CD](#integration-with-cicd).

## Benchmarks

### Ticking

These benchmarks are in `GameTestsPerformance`, and measure server ticks.

| Preset | Size | Description |
| --- | --- | --- |
| `network_push` | Types in the network | A network of 10 batteries that each hold a tenth of the types, of which each battery inserts or extracts one unit in every tick, while the network is observed in every tick, as by a reader part. Batteries push their changes to the network, so this must stay flat with the number of types |
| `network_poll` | Types in the network | The same, with pushing disabled, so that the network polls the batteries, which scales with their contents |
| `hoppers_chests` | Columns | 100 columns of a filled hopper, a chest, a hopper and a chest, of which the hoppers continuously move items downwards |
| `hoppers_batteries` | Columns | The same, with a battery instead of the upper chest |

The network benchmarks observe on the server thread, so that the observer times do not depend on thread scheduling.

### Stores

These benchmarks are in `GameTestsPerformanceStore`, and measure the time of a single operation, at 10, 1,000 and 100,000 types.

| Preset | Description |
| --- | --- |
| `store_insert_item`, `store_insert_fluid` | Inserting into the store |
| `store_extract_item`, `store_extract_fluid` | Extracting an exact type from the store |
| `store_extract_partial_item` | Extracting by item while ignoring data components, as when extracting by item from a network |
| `storage_transfer_item` | Inserting and extracting a unit through the ingredient storage capability |
| `itemhandler_transfer_item` | Inserting and extracting a unit through the item handler capability |
| `slotlessitemhandler_transfer_item` | Inserting and extracting a unit through the slotless item handler capability |
| `fluidhandler_transfer_fluid` | Inserting and extracting a unit through the fluid handler capability |
| `store_save_item`, `store_load_item` | Saving and loading the store, through compressed NBT as in save files |
| `store_file_item` | The size of the saved store, which is not a time |

Each benchmark fails when any of its operations has no effect, so that a broken operation can not pass as a fast one.

## Performance Metrics

- **NETWORK LOAD** (`avgPostTickTime`, ms): The time of the post-tick event at the end of each server tick,
  in which Integrated Dynamics ticks all networks, including the observation of their batteries.
- **SERVER LOAD** (`avgServerTickTime`, ms): The time of the entire server tick, including the network ticking and the hoppers.
- **SERVER ALLOCATION** (`avgServerAllocation`, bytes): The memory that the server thread allocates during a server tick.
  This does not depend on the speed of the machine, so it is the most stable metric across runs.
- **OPERATION** (`avgOperationTime`, ms): The time of a single store operation.
- **FILE SIZE** (`serializedBytes`, bytes): The size of a saved store.

The ticks are measured with `TickBenchmark` of CyclopsCore.

## Methodology

The benchmarks are designed so that two runs of the same commit report nearly the same values:

- **Rounds**: Each benchmark is measured in 5 rounds. The reported value is the median of the rounds,
  and the results also contain the fastest and slowest round (`min...` and `max...`), which the pull request comparison uses.
- **Warmup**: Ticking benchmarks tick 200 times before measuring, so that the network settles and the JIT has compiled the code.
  Store benchmarks create a new store for each round, and perform up to 50,000 unmeasured operations on it,
  followed by a garbage collection, so that the garbage of the setup is not attributed to the measurement.
- **Duration**: Ticking benchmarks measure 40 ticks per round,
  so that the rounds together last as long as the single measurement of 200 ticks that they replaced.
  Store benchmarks measure 200,000 operations per round, or fewer for saving and loading, which take time proportional to the number of types.
- **Isolation**: The structures of finished game tests stay in the world, and their networks and hoppers keep ticking.
  Therefore, benchmark runs only register the performance tests (`IntegratedStorage#getGameTestClasses`),
  and not the tests of Cyclops Core (see `build.gradle`).
  Each benchmark removes everything it created.
- **No coverage**: The JaCoCo agent is not attached to benchmark runs, as its instrumentation slows down the measured code.

Even so, separate runs of the same commit can differ more than the rounds within a run, for example when the JIT compiles some code differently.
Results of different machines differ even more, so only compare results that were measured on the same machine in the same job.

## Game Test Execution

```bash
PERFORMANCE_BENCHMARK_ENABLED=true ./gradlew runGameTestServer
```

This writes the results to `run/logs/benchmark_results.txt`.
When `PERFORMANCE_BENCHMARK_ENABLED` is not set, all performance tests succeed immediately,
so that regular `./gradlew runGameTestServer` runs are not slowed down.

## Result Format

Results are written in the following format, of which the values are medians:
```
preset=network_push size=10000 avgPostTickTime=0.197483 minPostTickTime=0.135246 maxPostTickTime=0.198010 avgServerTickTime=0.497651 minServerTickTime=0.375344 maxServerTickTime=0.524565 avgServerAllocation=46178 minServerAllocation=43384 maxServerAllocation=47901
preset=store_insert_item size=1000 avgOperationTime=0.000200 minOperationTime=0.000171 maxOperationTime=0.000213
preset=store_file_item size=100000 serializedBytes=684999
```

Results are then converted to JSON format for the benchmark action by `.github/benchmark_results.py parse`,
with a metric per value, such as `NETWORK LOAD: network_push_size_10000`, `OPERATION: store_insert_item_size_1000` and `FILE SIZE: store_file_item_size_100000`.

## Pull Request Comparison

On every pull request, the `Benchmark Comparison` job of `.github/workflows/performance.yml`
checks out both the merge commit of the pull request and its first parent, the base branch commit it was merged onto,
and runs the benchmarks of both on the same runner.
Results of different runners can not be compared, as their speed differs too much.
The benchmarks of base and head run alternately, three times each (`BENCHMARK_RUNS`),
and the comparison uses the median of their runs.
Their results are never stored.

The `Performance Comparison` job then renders a comparison with `.github/benchmark_results.py compare`,
which is shown in the summary of the workflow run.
The `Performance Comment` workflow (`.github/workflows/performance-comment.yml`) posts it as a comment on the pull request,
and updates that comment on later pushes.
It is a separate workflow, as workflows of pull requests from forks can not comment.
GitHub only runs `workflow_run` workflows from the default branch,
so comments are only posted once that workflow exists on the default branch.

A difference is only listed as slower or faster when it exceeds both a factor and an absolute difference of its metric (see `THRESHOLDS` in `.github/benchmark_results.py`),
and when no round of any run of base overlaps with a round of any run of head.
All other differences are noise, which is shown in the full table.
The comparison warns when a pull request changes the benchmarks themselves, as base and head then measure different things.
It then lists differences as higher or lower instead of slower or faster, since they do not show whether performance changed.
The ticks are timed by `TickBenchmark` of CyclopsCore, so a change to it arrives with a new CyclopsCore version, which the comparison does not warn about.

### Calibrating the thresholds

The thresholds must exceed the differences between two runs of the same commit on the same runner.
These can be measured by running the `Performance` workflow manually (`workflow_dispatch`) without a `base` input,
which compares a commit against itself.
Run this several times (manual runs do not cancel each other), and set each threshold above the largest differences of its metric.
The thresholds and the number of runs were calibrated on 8 local runs and 2 manual runs of the workflow:

- Some benchmarks settle into a faster or a slower state in each server run, which differ up to 4x, such as `network_push` at 100 types, and `store_insert_fluid` at 100,000 types.
  Their rounds agree within a run, the order of the benchmarks is the same in every run, and running the same benchmark repeatedly in one server makes it faster each time, so this most likely comes from the JVM, such as its compilation of the code, rather than from these mods.
  The vanilla `hoppers_chests` benchmark varies in the same way.
- Comparing the local runs with each other, the medians of 2 runs of these benchmarks differed often enough that 30% of the comparisons would list a change.
  With 3 runs and the current thresholds, none of the 280 comparisons of the local runs and the 20 comparisons of 2 manual runs of the workflow with 3 runs each do.
- The absolute differences of `NETWORK LOAD` and `SERVER LOAD` are 0.1 ms and 0.5 ms, above the differences of the small network and hopper benchmarks between runs.
  The absolute difference of `OPERATION` is 0.00001 ms, as most operations take less than 0.0005 ms.
- `store_insert_fluid` and `store_extract_fluid` at 100,000 types have a factor of 2.5, as they vary the most between runs, even though their prototypes spread equally well over hash buckets in each run.

`FILE SIZE` lists every difference, as file sizes do not vary between runs.
The `base` input can also be set to another commit, branch or tag, to compare against it without a pull request.

## Integration with CI/CD

The performance workflow runs on:
- Every push to any `master*` or `feature*` branch, of which the results are stored
- Every pull request, which is compared against its base branch (see above)

The `benchmark-action/github-action-benchmark` GitHub action stores the results of pushes in the
`CyclopsMC/IntegratedStorage/<branch>/benchmarks` directory of the `CyclopsMC/cyclops-performance-results` repository,
and generates historical performance charts.

## Adding New Benchmarks

- For a ticking benchmark, add a `@GameTest` method to `GameTestsPerformance` with its own test environment
  (a `performance_*` file in `src/main/resources/data/integratedstorage/test_environment/`),
  so that it runs in isolation from the other benchmarks, and call `measure` once its setup is in place.
- For a store benchmark, add a `@GameTest` method with its own test environment to `GameTestsPerformanceStore`.

The workflow will automatically execute and track the new benchmark.
