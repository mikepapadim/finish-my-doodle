# Finish My Doodle

Draw a circle and say "cat". A neural network finishes your drawing in twelve ways while you draw, and starts over with every
line you add. Say "owl" and the same circle becomes twelve owls.

It is all Java. The network is built, trained and run with [jitNN](https://github.com/beestream-ai/jitNN).
[TornadoVM](https://github.com/beehive-lab/TornadoVM) compiles it for the GPU while the program runs, and a
[Quarkus](https://quarkus.io) server puts it on a page.

![A circle becomes a cat, an owl, a face and a flower; two wheels become a bicycle](media/finish-my-doodle.gif)

[The same as a video](media/finish-my-doodle.mp4)

## Run it

With [JBang](https://www.jbang.dev), without cloning anything:

```bash
jbang finish@mikepapadim/finish-my-doodle
```

Or from a clone:

```bash
git clone https://github.com/mikepapadim/finish-my-doodle && cd finish-my-doodle
jbang finish
```

Then open http://localhost:8087. The trained network is in this repository (14 MB); there is no data to download. TornadoVM and
everything else comes from Maven Central; there is no SDK to install.

You need Linux x86-64, an NVIDIA GPU with 4 GB of free memory and its driver, and the CUDA toolkit 12.6 or newer. JBang fetches
JDK 25 if you do not have it.

**Mac:** the Metal driver for Apple silicon is included, but nobody has run this demo on a Mac yet.
[MAC_TESTING.md](MAC_TESTING.md) lists what is left to test.

| Setting | Default | |
|---|---|---|
| `PORT` | 8087 | the server listens on localhost only |
| `GPU_MEMORY` | 3GB | the most that TornadoVM may use |

### Start faster with Leyden

```bash
./run.sh
```

The first run builds the demo and records an [AOT cache](https://openjdk.org/jeps/514) (69 MB) while it loads the network once. Later
runs start from that cache. It needs JDK 25 on the `PATH` or in `JAVA_HOME`, and works only with the JDK that made it, so it is
made on your machine. `./run.sh --plain` starts without it.

| Median of 5 starts, RTX 3070 | Without the cache | With it |
|---|---:|---:|
| The page answers | 550 ms | 177 ms |
| The network is ready on the GPU | 3.4 s | 2.7 s |

The cache holds loaded classes and method profiles of the JVM. Compiling the network for the GPU is not in it, and that is most of the
time that remains.

With Maven: `mvn quarkus:dev -Djvm.args="--enable-native-access=ALL-UNNAMED"`, or `mvn package` for the tests, which need the GPU.

## Try

1. **Draw one line.** A circle is enough. White lines are yours, orange ones are the network's.
2. **Change the name.** Pick one below the pad or type any of the 345. The same line becomes something else.
3. **Choose "anything".** Now the network has to guess what you had in mind.
4. **Press "Other endings".** Same line, same name, twelve new drawings.
5. **Show the code.** The loop that paints, the network and its training step.

## How it works

```
your lines ──> 64 x 64 dots ─┐
the name ────────────────────┼─> network (jitNN) ─> a direction ─> one step ─┐
noise ─> twelve pictures ────┘        ^                                      │
                                      └────────────── 16 times ──────────────┘
```

1. **It starts from noise.** Twelve pictures of random dots, a different one for each ending.
2. **The network points the way.** It sees a noisy picture, your lines, the name and how far along it is, and answers with a
   direction for every dot: more ink or less. All twelve pictures take a small step that way. After 16 steps the noise has become
   a drawing. This is flow matching, a close relative of the diffusion models that make pictures from text.
3. **The name pulls harder than it should.** Each step asks twice, with the name and without it. The difference between
   the answers is what the name changes, and the program exaggerates it 5 times. Cats look more like cats for it
   (classifier-free guidance).
4. **The page sees every step.** Quarkus sends the twelve pictures over a WebSocket after each one. When you draw on, it drops what
   it was painting and starts again with the new line.

The network is a U-Net: it shrinks the picture to 8 x 8 to see it as a whole, with attention so that a second ear knows of the first,
and goes back up for the details. It has 6.9 million parameters and is [one file](src/main/java/demo/finish/Network.java).

jitNN does not run a layer when it is called. It records the operations and compiles them into one TornadoVM task graph when the
result is read; every later step replays that graph. Training works the same way, with the forward pass, the backward pass and the AdamW
step in one graph. The kernels are Java methods that TornadoVM compiles to CUDA C++.

## How good, how fast

On an RTX 4090, twelve endings take 55 ms, or about 80 ms with every step sent to the page: quick enough to follow the pen.

Do the drawings look like what was asked for? The network of [Doodle Search](https://github.com/mikepapadim/doodle-search), which names
drawings, was the judge. It saw 232 drawings from 58 categories that this network was not trained on, cut off after 30% of the
pen's points, and the twelve endings that this network gave each of them.

| | Right name first | Right name in the top five |
|---|---|---|
| The first 30% of the lines | 3% | 9% |
| Finished by the network | **66%** | **87%** |
| Finished by the person who drew it | 62% | 88% |

Being recognised is not the same as being good: the network exaggerates what is typical of a name, and that helps here. It
draws like the people it learned from, who had 20 seconds. Common things work best; look closely and there are odd lines.

## Train it yourself

```bash
jbang finish --train
```

It downloads 70 MB of drawings to `~/.cache/finish-my-doodle` and writes `finish.safetensors`; copy that to `src/main/resources`.
Google recorded each drawing point by point. That is the whole trick: the network gets the first points, and has to come up
with the rest. The 40,000 steps took 57 minutes on an RTX 4090 with 24 GB.
`STEPS=2000` gives a first impression in about three minutes. It needs
17 GB of GPU memory and 18 GB of main memory.

## Data and license

Trained on the [Quick, Draw! dataset](https://github.com/googlecreativelab/quickdraw-dataset) by Google,
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The code is under the [Apache License 2.0](LICENSE).

See also [Doodle Search](https://github.com/mikepapadim/doodle-search): it names your drawing and finds similar ones among a million.
