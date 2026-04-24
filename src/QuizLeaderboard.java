package src;

import java.net.HttpURLConnection;
import java.net.URL;
import java.io.*;
import java.util.*;

import org.json.JSONArray;
import org.json.JSONObject;

public class QuizLeaderboard {

    private static final String BASE_URL = "https://devapigw.vidalhealthtpa.com/srm-quiz-task";
    private static final String REG_NO = "AP23110011014";

    // (roundId + "_" + participant) -> score (all duplicates have same score, so any strategy works)
    private static final Map<String, Integer> bestScorePerEvent = new LinkedHashMap<>();

    public static void main(String[] args) {
        try {
            System.out.println("=== Quiz Leaderboard System ===\n");

            pollAndProcess();

            Map<String, Integer> leaderboard = buildLeaderboard();
            List<Map.Entry<String, Integer>> sorted = sortLeaderboard(leaderboard);
            int totalScore = printLeaderboard(sorted);
            submitLeaderboard(sorted, totalScore);

        } catch (Exception e) {
            System.err.println("Fatal error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // -------------------------------------------------------------------------
    // Poll exactly poll=0 through poll=9, one time each
    // -------------------------------------------------------------------------

    private static void pollAndProcess() throws Exception {
        for (int poll = 0; poll <= 9; poll++) {
            System.out.println("Polling poll=" + poll + "...");

            String response = fetchApiData(poll);

            if (response != null) {
                processResponse(response, poll);
            } else {
                System.out.println("  WARNING: No data received for poll=" + poll);
            }

            if (poll < 9) {
                Thread.sleep(1000);
            }
        }

        System.out.println("\nUnique (roundId+participant) events collected: " + bestScorePerEvent.size());
    }

    // -------------------------------------------------------------------------
    // Process one poll response — deduplicate by (roundId + participant)
    // Duplicate entries always carry the same score, so first-seen is fine
    // -------------------------------------------------------------------------

    private static void processResponse(String response, int pollIndex) {
        if (response == null || response.isEmpty()) return;

        JSONObject json = new JSONObject(response);

        if (!json.has("events")) {
            System.out.println("  No 'events' in poll=" + pollIndex);
            return;
        }

        JSONArray events = json.getJSONArray("events");
        int newEvents = 0;

        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.getJSONObject(i);

            String roundId     = event.getString("roundId");
            String participant = event.getString("participant");
            int score          = event.getInt("score");
            String key         = roundId + "_" + participant;

            if (!bestScorePerEvent.containsKey(key)) {
                bestScorePerEvent.put(key, score);
                newEvents++;
            }
        }

        System.out.println("  poll=" + pollIndex + " OK — "
                + events.length() + " events received, "
                + newEvents + " new unique events added.");
    }

    // -------------------------------------------------------------------------
    // Aggregate: sum scores per participant across all unique (roundId+participant) pairs
    // -------------------------------------------------------------------------

    private static Map<String, Integer> buildLeaderboard() {
        Map<String, Integer> leaderboard = new LinkedHashMap<>();

        for (Map.Entry<String, Integer> entry : bestScorePerEvent.entrySet()) {
            String key         = entry.getKey();
            int score          = entry.getValue();
            // Key format: "roundId_participant" — participant is always after last underscore
            String participant = key.substring(key.lastIndexOf('_') + 1);

            leaderboard.merge(participant, score, Integer::sum);
        }

        return leaderboard;
    }

    // -------------------------------------------------------------------------
    // Sort leaderboard descending by totalScore
    // -------------------------------------------------------------------------

    private static List<Map.Entry<String, Integer>> sortLeaderboard(Map<String, Integer> leaderboard) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(leaderboard.entrySet());
        list.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        return list;
    }

    // -------------------------------------------------------------------------
    // Print leaderboard, return total score
    // -------------------------------------------------------------------------

    private static int printLeaderboard(List<Map.Entry<String, Integer>> list) {
        System.out.println("\n=== FINAL LEADERBOARD ===");
        int total = 0;

        for (Map.Entry<String, Integer> entry : list) {
            System.out.printf("  %-15s -> %d%n", entry.getKey(), entry.getValue());
            total += entry.getValue();
        }

        System.out.println("\nTotal Score: " + total);
        return total;
    }

    // -------------------------------------------------------------------------
    // Submit leaderboard to API
    // -------------------------------------------------------------------------

    private static void submitLeaderboard(List<Map.Entry<String, Integer>> list, int totalScore) throws Exception {
        URL url = new URL(BASE_URL + "/quiz/submit");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);

        // Build leaderboard array
        JSONArray leaderboardArray = new JSONArray();
        for (Map.Entry<String, Integer> entry : list) {
            JSONObject obj = new JSONObject();
            obj.put("participant", entry.getKey());
            obj.put("totalScore", entry.getValue());
            leaderboardArray.put(obj);
        }

        // Build request body
        JSONObject requestBody = new JSONObject();
        requestBody.put("regNo", REG_NO);
        requestBody.put("leaderboard", leaderboardArray);
        requestBody.put("totalScore", totalScore);

        System.out.println("\nSubmitting payload:");
        System.out.println(requestBody.toString(2));

        byte[] bodyBytes = requestBody.toString().getBytes("UTF-8");
        conn.setRequestProperty("Content-Length", String.valueOf(bodyBytes.length));

        try (OutputStream os = conn.getOutputStream()) {
            os.write(bodyBytes);
            os.flush();
        }

        int status = conn.getResponseCode();
        InputStream is = (status >= 200 && status < 300)
                ? conn.getInputStream()
                : conn.getErrorStream();

        BufferedReader reader = new BufferedReader(new InputStreamReader(is));
        StringBuilder responseBody = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) responseBody.append(line);
        reader.close();

        System.out.println("\n=== SUBMISSION RESPONSE (HTTP " + status + ") ===");
        System.out.println(responseBody);

        // Check if accepted
        try {
            JSONObject resp = new JSONObject(responseBody.toString());
            if (resp.optBoolean("isCorrect", false)) {
                System.out.println("\n SUCCESS: isCorrect = true!");
            } else {
                System.out.println("\n Not marked correct yet. Response: " + responseBody);
            }
        } catch (Exception ignored) {}
    }

    // -------------------------------------------------------------------------
    // HTTP GET with retry
    // -------------------------------------------------------------------------

    private static String fetchApiData(int poll) {
        String urlStr = BASE_URL + "/quiz/messages?regNo=" + REG_NO + "&poll=" + poll;
        int maxRetries = 3;

        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int status = conn.getResponseCode();

                if (status == 200) {
                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream()));
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                    reader.close();
                    return response.toString();
                } else {
                    System.out.println("  HTTP " + status + " on attempt " + attempt);
                }

            } catch (Exception e) {
                System.out.println("  Error attempt " + attempt + ": " + e.getMessage());
            }

            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
        }

        System.out.println("  Skipping poll=" + poll + " after all retries.");
        return null;
    }
}