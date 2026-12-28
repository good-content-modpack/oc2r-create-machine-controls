import os
from pathlib import Path
import subprocess
import tempfile
import unittest


class FixtureCleanupTest(unittest.TestCase):
    def test_rejected_submission_and_stop_cannot_skip_restore_or_publish_success(self):
        repo = Path(__file__).resolve().parents[1]
        cleanup = repo / 'src/nativeFixture/java/com/goodcontent/oc2rmachinecontrols/nativefixture/FixtureCleanup.java'
        source = '''package com.goodcontent.oc2rmachinecontrols.nativefixture;
import java.util.ArrayList;
import java.util.List;
final class CleanupCheck {
    public static void main(String[] args) {
        var steps = new ArrayList<String>();
        var reject = new IllegalStateException("submission rejected");
        var stop = new IllegalStateException("stop failed");
        var root = new AssertionError("initial test failure");
        boolean[] published = {false};
        try {
            try (var scope = new FixtureCleanup(
                () -> { steps.add("clear"); throw reject; },
                () -> { steps.add("stop"); throw stop; },
                () -> steps.add("restore"))) {
                if (args.length == 0) throw root;
            }
            published[0] = true;
        } catch (AssertionError failure) {
            if (failure != root || failure.getSuppressed().length != 1 || failure.getSuppressed()[0] != reject
                || reject.getSuppressed().length != 1 || reject.getSuppressed()[0] != stop) throw failure;
        } catch (IllegalStateException failure) {
            if (args.length == 0 || failure != reject || failure.getSuppressed().length != 1
                || failure.getSuppressed()[0] != stop) throw failure;
        }
        if (published[0] || !steps.equals(List.of("clear", "stop", "restore")))
            throw new AssertionError("Failed cleanup was treated as proof, or forced state survived");
    }
}'''
        with tempfile.TemporaryDirectory(dir=os.environ.get('TMPDIR', str(repo / 'build'))) as temp:
            path = Path(temp)
            test = path / 'CleanupCheck.java'
            test.write_text(source)
            subprocess.run(['javac', '--release', '17', '-d', temp, str(cleanup), str(test)], check=True)
            entry = 'com.goodcontent.oc2rmachinecontrols.nativefixture.CleanupCheck'
            for args in ([], ['otherwise-valid']):
                subprocess.run(['java', '-cp', temp, entry, *args], check=True)


if __name__ == '__main__':
    unittest.main()
