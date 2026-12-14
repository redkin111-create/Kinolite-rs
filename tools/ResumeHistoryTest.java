package org.kinolite.probe;

public final class ResumeHistoryTest {
    private static int checks;
    private static void eq(long actual, long expected) {
        checks++;
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] args) {
        ResumeHistory h = new ResumeHistory();
        h.save("сериал", "серия", 42000, 100000, false, false);
        eq(ResumeHistory.decode(h.encode()).get("сериал", "серия"), 42000);
        h.save("сериал", "серия", 42000, 100000, true, false);
        eq(h.get("сериал", "серия"), 0);
        h.save("live", "1", 1000, -1, false, true);
        eq(h.get("live", "1"), 0);
        h.save("s.a", "b", 10, 100, false, false);
        h.save("s", "a.b", 20, 100, false, false);
        eq(h.get("s.a", "b"), 10);
        eq(h.get("s", "a.b"), 20);
        h.save("s", "a.b", 100, 100, false, false);
        eq(h.get("s", "a.b"), 0);
        for (int i=0; i<=ResumeHistory.LIMIT; i++) h.save("s", "e"+i, 1, 100, false, false);
        eq(h.get("s", "e0"), 0);
        eq(ResumeHistory.decode(h.encode()).get("s", "e1"), 1);
        eq(ResumeHistory.decode(h.encode()+"garbage\n").get("s", "e100"), 1);
        eq(ResumeHistory.decode("x".repeat(80001)).get("s", "e1"), 0);
        h.save("", "e", 10, 100, false, false);
        eq(h.get("", "e"), 0);
        eq(new ResumeHistory().get("s", "e100"), 0);
        h.save("s", "e1", 99, -1, false, false);
        eq(ResumeHistory.decode(h.encode()).get("s", "e1"), 99);
        System.out.println("ResumeHistory: " + checks + " checks PASS");
    }
}
