package io.potb.case_mgmt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@SpringBootApplication
@RestController
@RequestMapping("/api/v1/cases")
public class Application {

    private static final Set<String> VALID_TRANSITIONS = Set.of(
        "Submitted:InReview", "InReview:Annotated", "Annotated:Recommended",
        "Recommended:Reported", "Reported:Closed", "InReview:Submitted"
    );

    private static final List<String> STATES = List.of(
        "Submitted", "InReview", "Annotated", "Recommended", "Reported", "Closed"
    );

    private final Map<String, Map<String, Object>> cases = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "case-mgmt");
    }

    @GetMapping("/states")
    public Map<String, Object> states() {
        return Map.of("states", STATES, "transitions", VALID_TRANSITIONS);
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody Map<String, Object> body) {
        String id = UUID.randomUUID().toString();
        Map<String, Object> record = new HashMap<>(body);
        record.put("id", id);
        record.put("status", "Submitted");
        record.put("createdAt", new Date().toInstant().toString());
        record.put("history", List.of(Map.of("status", "Submitted", "at", new Date().toInstant().toString())));
        cases.put(id, record);
        return record;
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable String id) {
        return cases.getOrDefault(id, Map.of("error", "not found"));
    }

    @GetMapping
    public Collection<Map<String, Object>> list(@RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String q) {
        return cases.values().stream()
            .filter(c -> status == null || status.equals(c.get("status")))
            .filter(c -> q == null || matchesSearch(c, q))
            .collect(Collectors.toList());
    }

    @GetMapping("/search")
    public List<Map<String, Object>> search(@RequestParam String q) {
        return cases.values().stream()
            .filter(c -> matchesSearch(c, q))
            .collect(Collectors.toList());
    }

    @PatchMapping("/{id}/transition")
    public Map<String, Object> transition(@PathVariable String id, @RequestBody Map<String, String> body) {
        Map<String, Object> record = cases.get(id);
        if (record == null) return Map.of("error", "not found");
        String current = (String) record.get("status");
        String target = body.get("status");
        if (!VALID_TRANSITIONS.contains(current + ":" + target)) {
            return Map.of("error", "invalid transition", "from", current, "to", target);
        }
        record.put("status", target);
        @SuppressWarnings("unchecked")
        List<Map<String, String>> history = (List<Map<String, String>>) record.computeIfAbsent("history", k -> new ArrayList<>());
        history.add(Map.of("status", target, "at", new Date().toInstant().toString()));
        return record;
    }

    private boolean matchesSearch(Map<String, Object> c, String q) {
        String lower = q.toLowerCase();
        return c.entrySet().stream()
            .filter(e -> e.getValue() instanceof String)
            .anyMatch(e -> ((String) e.getValue()).toLowerCase().contains(lower));
    }
}
