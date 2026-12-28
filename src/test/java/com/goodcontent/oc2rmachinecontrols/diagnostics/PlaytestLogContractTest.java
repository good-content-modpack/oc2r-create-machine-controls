package com.goodcontent.oc2rmachinecontrols.diagnostics;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.regex.Pattern;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;

/** The same pure contract runs in each owning repository and can run via main without Minecraft. */
public final class PlaytestLogContractTest {
    private static final class Capture implements PlaytestLog.Sink {
        boolean debug = true, trace, info = true;
        String detailCategory;
        final List<String> messages = new ArrayList<>();
        public boolean enabled(String category, String level) {
            return level.equals("INFO") ? info : (detailCategory == null || category.equals(detailCategory))
                && (level.equals("TRACE") ? trace : debug);
        }
        public void write(String category, String level, String message) { messages.add(level + " " + message); }
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    @Test public void disabledIsLazyAndStatusIsExplicit() {
        Capture sink = new Capture(); sink.debug = false;
        PlaytestLog log = new PlaytestLog("test_mod", sink, () -> 0L, new Properties());
        log.debug("action", "try", PlaytestLog.Context.server("minecraft:overworld", 4), "rejected", "ordinary", () -> { throw new AssertionError("disabled supplier"); });
        check(sink.messages.isEmpty(), "disabled detail emitted");
        log.status("common");
        check(sink.messages.size() == 1 && sink.messages.get(0).contains("mode=normal"), "missing disabled status");
    }
    @Test public void globalBudgetSummariesAndTeardownDoNotRearmAllowance() {
        Capture sink = new Capture(); AtomicLong now = new AtomicLong();
        PlaytestLog log = new PlaytestLog("test_mod", sink, now::get, new Properties());
        for (int i = 0; i < 100; i++) log.event("action", "attempt", "server", "rejected", "not_ready", () -> " input=one");
        check(sink.messages.size() == 20, "burst is not twenty");
        log.reset("server");
        int afterReset = sink.messages.size();
        log.event("action", "attempt", "server", "rejected", "not_ready", () -> { throw new AssertionError("reset bypassed bucket"); });
        check(sink.messages.size() == afterReset, "reset replenished budget");
        now.set(30_000_000_000L); log.summary("server");
        check(sink.messages.stream().anyMatch(s -> s.contains("attempted=100") && s.contains("emitted=20") && s.contains("suppressed=80")), "summary lost totals");
        log.event("other", "later", "server", "accepted", "committed", () -> "");
        check(sink.messages.get(sink.messages.size() - 1).contains("event=later"), "time failed to refill");
    }
    @Test public void boundedCardinalityEscapingAndLength() {
        Capture sink = new Capture(); AtomicLong now = new AtomicLong();
        PlaytestLog log = new PlaytestLog("test_mod", sink, now::get, new Properties());
        for (int i = 0; i < 400; i++) log.event("action", "attempt", "server", "rejected", "reason_" + i, () -> "");
        check(log.aggregationKeys() == 256, "unbounded aggregation keys");
        now.set(30_000_000_000L); log.summary("server");
        check(log.aggregationKeys() == 0, "expired keys retained");
        check(sink.messages.stream().anyMatch(s -> s.contains("overflow=144")), "overflow missing");
        log.event("action", "escaped", "server", "accepted", "test", () -> PlaytestLog.fields("value", "a\nb\r\t\"\\"));
        String escaped = sink.messages.get(sink.messages.size() - 1);
        check(!escaped.contains("\n") && !escaped.contains("\r") && !escaped.contains("\t"), "multiline record");
        now.addAndGet(1_000_000_000L);
        log.event("action", "bounded", "server", "accepted", "test", () -> " value=" + "x".repeat(10000));
        String bounded = sink.messages.get(sink.messages.size() - 1);
        check(bounded.substring(bounded.indexOf("BC_PLAYTEST")).length() <= 2048, "record too long");
        check(bounded.contains("truncated=true"), "truncation not reported");
    }
    private static final Pattern FIELD = Pattern.compile(" +([A-Za-z0-9_.:-]+)=(\"(?:[^\"\\\\]|\\\\.)*\"|[^\" ]+)");
    private static Map<String, String> parse(String line) {
        String body = line.substring(line.indexOf("BC_PLAYTEST") + "BC_PLAYTEST".length());
        var result = new LinkedHashMap<String, String>();
        var fields = FIELD.matcher(body);
        int next = 0;
        while (fields.find()) {
            check(fields.start() == next, "malformed field: " + body.substring(next));
            check(result.put(fields.group(1), decode(fields.group(2))) == null, "duplicate field: " + fields.group(1));
            next = fields.end();
        }
        check(next == body.length(), "record ended inside a field");
        return result;
    }
    private static String decode(String token) {
        if (!token.startsWith("\"")) return token;
        var out = new StringBuilder();
        for (int i = 1; i < token.length() - 1; i++) {
            char ch = token.charAt(i);
            if (ch == '\\') {
                ch = token.charAt(++i);
                if (ch == 'u') {
                    out.append((char) Integer.parseInt(token.substring(i + 1, i + 5), 16)); i += 4;
                    continue;
                }
                ch = switch (ch) { case 'n' -> '\n'; case 'r' -> '\r'; case 't' -> '\t'; default -> ch; };
            }
            out.append(ch);
        }
        return out.toString();
    }
    @Test public void originalControlsAndLiteralEscapesStayDistinctAtWholeFieldBoundaries() {
        Capture sink = new Capture();
        PlaytestLog log = new PlaytestLog("test_mod", sink, () -> 0L, new Properties());
        String detail = "snow ☃ 😀 \\" + '\n' + '\t' + '\r' + '"';
        log.event("action", "record", "server", "observed", "test", () -> PlaytestLog.fields(
            "actual", detail, "literal", "\\n\\r\\t", "large", (detail + " ").repeat(2000)));
        Map<String, String> fields = parse(sink.messages.get(0));
        check(fields.get("actual").equals(detail) && fields.get("literal").equals("\\n\\r\\t"), "lossy escaping");
        check(fields.get("truncated").equals("true") && !fields.containsKey("large"), "partial quoted field leaked");
        log.event("a", "raw", "server", "observed", "reason", () -> " keep=1 data=\"" + "x \\".repeat(2000) + "\"");
        fields = parse(sink.messages.get(1));
        check(fields.get("keep").equals("1") && !fields.containsKey("data") && fields.get("truncated").equals("true"), "raw cutoff split a field");
    }
    @Test public void tupleCountersAndIndexedRowsSurviveDelimitersAndLossyDisplayKeys() {
        Capture sink = new Capture();
        PlaytestLog log = new PlaytestLog("test_mod", sink, () -> 0L, new Properties());
        String longEvent = "e".repeat(92);
        for (String[] key : new String[][]{{"a.b","c","d"},{"a","b.c","d"}, {"a/b", "e", "d"}, {"a_b", "e", "d"},
                {"c",longEvent,"one"},{"c",longEvent,"two"}})
            log.event(key[0], key[1], "server", "observed", key[2], () -> "");
        check(log.aggregationKeys() == 6, "colliding counters merged");
        log.reset("server");
        Map<String, String> summary = parse(sink.messages.get(sink.messages.size() - 1));
        for (int i = 0; i < 6; i++) check("1".equals(summary.get("count." + i + ".count")), "missing count row " + i);
        check(summary.get("count.2.category").equals("a/b") && summary.get("count.3.category").equals("a_b"), "sanitized keys replaced identity");
        check(summary.get("count.4.event").equals(longEvent) && summary.get("count.5.reason").equals("two"), "long tuple was truncated");
    }
    @Test public void ownerFocusAndStartupUseActualProducerSelectorsAndLevels() {
        Capture sink = new Capture(); sink.trace = true; sink.detailCategory = "network";
        Properties props = new Properties(); props.setProperty("bc.playtest.trace.test_mod.dimension", "minecraft:overworld");
        props.setProperty("bc.playtest.trace.test_mod.subject", "00000000-0000-0000-0000-000000000001");
        var position = new PlaytestLog("test_mod", sink, () -> 0L, props, PlaytestLog.Focus.POSITION, "network");
        position.status("server");
        check(parse(sink.messages.get(0)).get("detail_level").equals("TRACE"), "network TRACE missing from startup");
        check(!position.traceEnabled("network") && sink.messages.get(1).contains("position_required"), "network accepted UUID-only focus");
        sink.detailCategory = "status";
        new PlaytestLog("test_mod", sink, () -> 0L, props, PlaytestLog.Focus.POSITION, "network").status("server");
        check(parse(sink.messages.get(2)).get("mode").equals("normal"), "status logger claimed network DEBUG");
        props.remove("bc.playtest.trace.test_mod.subject"); props.setProperty("bc.playtest.trace.test_mod.pos", "1,2,3");
        sink.detailCategory = "fuel";
        var train = new PlaytestLog("test_mod", sink, () -> 0L, props, PlaytestLog.Focus.SUBJECT, "fuel");
        check(!train.traceEnabled("fuel") && sink.messages.get(3).contains("subject_required"), "train accepted position-only focus");
    }
    @Test public void noticeWaitsForStatusInfoWithoutLeakingRejectedContext() {
        Capture sink = new Capture(); sink.trace = true; sink.info = false;
        String subject = "00000000-0000-0000-0000-000000000001";
        var context = new PlaytestLog.Context("server", "test:secret", 7, subject, "1,2,3");
        var log = new PlaytestLog("test_mod", sink, () -> 0L, new Properties());
        log.trace("detail", "raw", context, "observed", "trace", () -> " input=invalid");
        check(sink.messages.isEmpty(), "disabled status received a write");
        sink.info = true;
        log.trace("detail", "raw", context, "observed", "trace", () -> "");
        log.traceEnabled("detail");
        check(sink.messages.size() == 1, "notice lost or duplicated");
        Map<String, String> fields = parse(sink.messages.get(0));
        for (String key : List.of("subject", "pos", "dimension", "tick")) check(!fields.containsKey(key), "notice leaked " + key);
    }
    @Test public void suppressedMatchesDoNotStartFocusWindowAndTraceFirstUsesRefilledToken() {
        Capture sink = new Capture(); sink.trace = true;
        AtomicLong now = new AtomicLong();
        Properties props = new Properties(); props.setProperty("bc.playtest.trace.test_mod.dimension", "minecraft:overworld");
        props.setProperty("bc.playtest.trace.test_mod.pos", "1,2,3");
        var context = new PlaytestLog.Context("server", "minecraft:overworld", 3, "", "1,2,3");
        var log = new PlaytestLog("test_mod", sink, now::get, props);
        for (int i = 0; i < 20; i++) log.debug("network", "scan", context, "observed", "tick", () -> "");
        log.trace("network", "focus", context, "observed", "tick", () -> { throw new AssertionError("empty bucket"); });
        now.set(61_000_000_000L);
        check(log.traceEnabled("network"), "a suppressed match started the expiration clock");
        for (int i = 0; i < 20; i++) log.debug("network", "scan", context, "observed", "tick", () -> "");
        now.addAndGet(500_000_000L);
        log.trace("network", "focus", context, "observed", "tick", () -> "");
        log.debug("network", "scan", context, "observed", "tick", () -> { throw new AssertionError("trace did not get first token"); });
        check(sink.messages.get(sink.messages.size() - 1).startsWith("TRACE "), "refilled token did not reach focused trace");
    }
    @Test public void traceRequiresValidMatchingFocusAndExpiresWithoutRearming() {
        Capture sink = new Capture(); sink.trace = true;
        AtomicLong now = new AtomicLong();
        PlaytestLog.Context context = new PlaytestLog.Context("server", "minecraft:overworld", 4, "00000000-0000-0000-0000-000000000001", "1,2,3");
        PlaytestLog absent = new PlaytestLog("test_mod", sink, now::get, new Properties());
        absent.trace("detail", "one", context, "observed", "focus", () -> { throw new AssertionError("absent focus evaluated"); });
        absent.trace("detail", "two", context, "observed", "focus", () -> "");
        check(sink.messages.size() == 1 && sink.messages.get(0).contains("focus_required"), "missing focus notice floods");
        Properties props = new Properties(); props.setProperty("bc.playtest.trace.test_mod.dimension", "minecraft:overworld");
        props.setProperty("bc.playtest.trace.test_mod.subject", context.subject());
        PlaytestLog focused = new PlaytestLog("test_mod", sink, now::get, props);
        int before = sink.messages.size();
        focused.trace("detail", "wrong", PlaytestLog.Context.server("minecraft:the_nether", 4), "observed", "focus", () -> { throw new AssertionError("wrong focus evaluated"); });
        check(sink.messages.size() == before, "wrong trace focus accepted");
        focused.trace("detail", "match", context, "observed", "focus", () -> "");
        check(sink.messages.get(sink.messages.size() - 1).startsWith("TRACE "), "focused trace absent");
        now.set(60_000_000_000L);
        focused.trace("detail", "expired", context, "observed", "focus", () -> { throw new AssertionError("expired trace evaluated"); });
        focused.reset("server"); int after = sink.messages.size();
        focused.trace("detail", "still_expired", context, "observed", "focus", () -> { throw new AssertionError("trace rearmed"); });
        check(sink.messages.size() == after, "reset rearmed trace");
        props.setProperty("bc.playtest.trace.test_mod.pos", "1,2,3");
        PlaytestLog ambiguous = new PlaytestLog("test_mod", sink, now::get, props);
        check(!ambiguous.traceEnabled("detail"), "ambiguous trace focus accepted");
        props.remove("bc.playtest.trace.test_mod.subject");
        props.setProperty("bc.playtest.trace.test_mod.pos", "9999999999,0,0");
        check(!new PlaytestLog("test_mod", sink, now::get, props).traceEnabled("detail"), "overflowing block coordinate accepted");
    }
    @Test public void sourceIdentityIsBoundedAndRejectsOtherModsOrMalformedMetadata() {
        PlaytestLog log = new PlaytestLog("test_mod", new Capture(), () -> 0L, new Properties());
        String head = "a".repeat(40);
        String valid = "schema=bc.custom_mod_source.v1\nrepository=test-mod\nmod_id=test_mod\ncommit=" + head + "\n";
        java.util.function.Function<String, String> parse = text -> log.sourceIdentity(new java.io.ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        check(parse.apply(valid).equals(head), "valid own source HEAD unavailable");
        check(parse.apply(valid.replace("mod_id=test_mod", "mod_id=other_mod")).equals("UNKNOWN"), "another mod source HEAD accepted");
        check(parse.apply(valid.replace(head, "not-a-commit")).equals("UNKNOWN"), "malformed source HEAD accepted");
        check(parse.apply(valid.replace("v1", "v2")).equals("UNKNOWN"), "unknown metadata schema accepted");
        check(parse.apply(valid + "x".repeat(16385)).equals("UNKNOWN"), "unbounded metadata accepted");
        check(parse.apply("schema=\\uZZZZ").equals("UNKNOWN"), "malformed properties raised into gameplay");
    }
    @Test public void concurrentProducersShareOneBudget() throws Exception {
        Capture sink = new Capture(); PlaytestLog log = new PlaytestLog("test_mod", sink, () -> 0L, new Properties());
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) threads.add(new Thread(() -> {
            for (int j = 0; j < 100; j++) log.event("action", "concurrent", "server", "observed", "test", () -> "");
        }));
        for (Thread thread : threads) thread.start(); for (Thread thread : threads) thread.join();
        check(sink.messages.size() == 20, "concurrent producers bypassed global bucket");
        log.reset("server");
        check(sink.messages.stream().anyMatch(s -> s.contains("attempted=800") && s.contains("suppressed=780")), "concurrent accounting lost");
    }
    public static void main(String[] args) throws Exception {
        PlaytestLogContractTest tests = new PlaytestLogContractTest();
        tests.disabledIsLazyAndStatusIsExplicit(); tests.globalBudgetSummariesAndTeardownDoNotRearmAllowance();
        tests.boundedCardinalityEscapingAndLength(); tests.traceRequiresValidMatchingFocusAndExpiresWithoutRearming();
        tests.concurrentProducersShareOneBudget(); tests.sourceIdentityIsBoundedAndRejectsOtherModsOrMalformedMetadata();
        tests.originalControlsAndLiteralEscapesStayDistinctAtWholeFieldBoundaries();
        tests.tupleCountersAndIndexedRowsSurviveDelimitersAndLossyDisplayKeys();
        tests.ownerFocusAndStartupUseActualProducerSelectorsAndLevels();
        tests.noticeWaitsForStatusInfoWithoutLeakingRejectedContext();
        tests.suppressedMatchesDoNotStartFocusWindowAndTraceFirstUsesRefilledToken();
        System.out.println("PlaytestLog contract: 11 cases passed");
    }
}
