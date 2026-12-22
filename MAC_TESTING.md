# Left to test on a Mac

The demo was built and tested on Linux with CUDA. The Metal driver (`tornado-drivers-metal`) and `tornado-mlx` are on the class path,
and jitNN should pick Metal by itself, but **none of this has run on a Mac**. jitNN's own tests of a U-Net, the kind of network
used here, have not run on Metal either, so step 3 matters most.

You need Apple silicon, JDK 25 (arm64), and 4 GB of free memory.

```bash
git clone https://github.com/mikepapadim/finish-my-doodle && cd finish-my-doodle
uname -m                                   # arm64
java -XshowSettings:properties -version 2>&1 | grep -E 'os.arch|java.specification.version'   # aarch64 and 25
unset TORNADOVM_HOME
```

## Checklist

- [ ] **1. Metal is picked.** `./run.sh --plain` ends with `the network is on the GPU (Metal) after ... ms`.
      If it says CPU, or `cannot paint`, stop here and report it. Ctrl+C stops the server.
- [ ] **2. It draws.** Open http://localhost:8087, draw a circle, keep the name "cat". Twelve cats appear in orange, and the circle stays
      where you drew it. Change the name to "owl", press "Other endings". Garbage, blank or identical pictures are a failure.
- [ ] **3. The tests pass.** `./mvnw package`: 6 tests, 0 failures. `PainterTest` runs the network on the GPU.
- [ ] **4. JBang works.** `jbang finish`, then step 2 again.
- [ ] **5. Leyden works.** `./run.sh --rebuild` prints `Recording the AOT cache, once`, then starts. Stop it and run `./run.sh`: it starts without
      recording. There must be no `[error][aot]` line.
- [ ] **6. Times.** Fill in the table: `started in` and `after ... ms` from the log, the last row from below the drawings on the page.

| | `./run.sh --plain` | `./run.sh` |
|---|---|---|
| Quarkus started in | | |
| Network ready after | | |
| Twelve endings take | | |

## If something fails

Try the same with `JAVA_OPTS="-Djitnn.backend=reference" ./run.sh --plain`. That runs on the CPU, without TornadoVM, and is very slow. If it draws
well, the fault is on the Metal side. Then open an issue with that answer and:

- the Mac's chip and macOS version (`sysctl -n machdep.cpu.brand_string; sw_vers`), and `java -version`
- the whole output of the command, and `target/quarkus-app/recording.log` for step 5
- a screenshot for step 2

When all of it passes, change the Mac note in the README and delete this file.
