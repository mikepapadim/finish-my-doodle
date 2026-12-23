///usr/bin/env -S -u TORNADOVM_HOME jbang "$0" "$@" ; exit $?
//JAVA 25+
//DESCRIPTION You start a drawing, and a neural network in Java on the GPU finishes it. Quarkus, jitNN, TornadoVM.
//DEPS io.quarkus:quarkus-bom:4.0.1@pom
//DEPS io.quarkus:quarkus-rest-jackson
//DEPS io.quarkus:quarkus-websockets-next
//DEPS ai.beestream:jitnn-nn:0.3.0
//DEPS io.github.beehive-lab:tornado-api:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-runtime:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-drivers-cuda:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-drivers-metal:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-cublas:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-cudnn:8.3.1-jdk22plus
//DEPS io.github.beehive-lab:tornado-mlx:8.3.1-jdk22plus
//SOURCES src/main/java/demo/finish/Main.java
//SOURCES src/main/java/demo/finish/Names.java
//SOURCES src/main/java/demo/finish/Strokes.java
//SOURCES src/main/java/demo/finish/Drawings.java
//SOURCES src/main/java/demo/finish/Network.java
//SOURCES src/main/java/demo/finish/Training.java
//SOURCES src/main/java/demo/finish/Painter.java
//SOURCES src/main/java/demo/finish/Studio.java
//SOURCES src/main/java/demo/finish/FinishSocket.java
//SOURCES src/main/java/demo/finish/FinishApi.java
//FILES application.properties=src/main/resources/application.properties
//FILES categories.txt=src/main/resources/categories.txt
//FILES finish.safetensors=src/main/resources/finish.safetensors
//FILES code/Network.java=src/main/java/demo/finish/Network.java
//FILES code/Painter.java=src/main/java/demo/finish/Painter.java
//FILES code/Training.java=src/main/java/demo/finish/Training.java
//FILES META-INF/resources/index.html=src/main/resources/META-INF/resources/index.html
//FILES META-INF/resources/style.css=src/main/resources/META-INF/resources/style.css
//FILES META-INF/resources/app.js=src/main/resources/META-INF/resources/app.js
//COMPILE_OPTIONS -parameters
//RUNTIME_OPTIONS --enable-native-access=ALL-UNNAMED -XX:MaxDirectMemorySize=24g
