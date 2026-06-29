package com.example.rag.embedding;

import ai.onnxruntime.*;
import java.nio.LongBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Proper ONNX MiniLM-L6-v2 embedding client.
 */
public class ONNXMiniLMEmbedding implements EmbeddingClient, AutoCloseable {

    private final OrtEnvironment env;
    private final OrtSession session;
    private final Map<String, Integer> vocab;

    private final int MAX_LEN = 128;  // Good default for legal articles

    public ONNXMiniLMEmbedding(Path modelPath, Path vocabPath) throws Exception {
        env = OrtEnvironment.getEnvironment();
        session = env.createSession(modelPath.toString(), new OrtSession.SessionOptions());

        // Load vocab
        List<String> lines = Files.readAllLines(vocabPath);
        vocab = new HashMap<>();
        int index = 0;
        for (String word : lines) {
            vocab.put(word.trim(), index++);
        }
        System.out.println("Loaded vocab size: " + vocab.size());
    }

    @Override
public float[] embed(String text) throws Exception {

    // ---- TOKENIZATION ----
    String[] tokens = text.toLowerCase().split("\\s+");

    long[] inputIds = new long[MAX_LEN];
    long[] attentionMask = new long[MAX_LEN];
    long[] tokenTypeIds = new long[MAX_LEN];

    Arrays.fill(tokenTypeIds, 0);

    int idx = 0;
    for (String tok : tokens) {
        if (idx >= MAX_LEN) break;
        inputIds[idx] = vocab.getOrDefault(tok, vocab.getOrDefault("[UNK]", 1));
        attentionMask[idx] = 1;
        idx++;
    }

    long[] shape = new long[]{1, MAX_LEN};

    OnnxTensor idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), shape);
    OnnxTensor maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(attentionMask), shape);
    OnnxTensor typeTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(tokenTypeIds), shape);

    Map<String, OnnxTensor> inputs = Map.of(
            "input_ids", idsTensor,
            "attention_mask", maskTensor,
            "token_type_ids", typeTensor
    );

    OrtSession.Result result = session.run(inputs);

    // ---- FIX: MODEL OUTPUT SHAPE = [1][128][384] ----
    float[][][] lastHidden = (float[][][]) result.get(0).getValue();

    float[][] tokenEmbeddings = lastHidden[0]; // [128][384]
    int dim = tokenEmbeddings[0].length;

    float[] pooled = new float[dim];
    int count = 0;

    for (float[] tokenVec : tokenEmbeddings) {
        if (tokenVec == null) continue;
        for (int d = 0; d < dim; d++) {
            pooled[d] += tokenVec[d];
        }
        count++;
    }

    for (int d = 0; d < dim; d++) {
        pooled[d] /= count;
    }

    return pooled;
}


    @Override
    public void close() throws Exception {
        session.close();
        env.close();
    }
}
