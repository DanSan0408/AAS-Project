const { describe, test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.resolve(__dirname, '../../..');

function read(relPath) {
    return fs.readFileSync(path.join(ROOT, relPath), 'utf8');
}

describe('Report submission instructions overflow, editor & independent submission deadline', () => {
    test('student_submissions.css prevents long URLs in instructions from overflowing', () => {
        const css = read('src/main/resources/static/css/student_submissions.css');
        assert.match(css, /\.simple-deliverable-card[\s\S]*?min-width:\s*0/);
        assert.match(css, /\.simple-instructions-box[\s\S]*?overflow:\s*hidden/);
        assert.match(css, /\.simple-instructions-box\s+span[\s\S]*?min-width:\s*0/);
        assert.match(css, /\.simple-instructions-box\s+span[\s\S]*?white-space:\s*pre-line/);
        assert.match(css, /\.simple-instructions-box\s+span[\s\S]*?overflow-wrap:\s*anywhere/);
        assert.match(css, /\.simple-instructions-box\s+a[\s\S]*?word-break:\s*break-all/);
    });

    test('student submission templates linkify instructions and show dedicated submission deadlines', () => {
        for (const tpl of [
            'src/main/resources/templates/student_submissions.html',
            'src/main/resources/templates/student_submit_single.html',
        ]) {
            const html = read(tpl);
            assert.match(html, /HtmlSanitizerUtil\)\.linkify\(assessment\.submissionInstructions\)/);
            assert.match(html, /Opens:/);
        }
    });

    test('admin submission configuration has separate open/deadline inputs, toolbar, and live preview', () => {
        const html = read('src/main/resources/templates/assessment_submission_configuration.html');
        assert.match(html, /name="submissionOpenAt"/);
        assert.match(html, /name="submissionDeadline"/);
        assert.match(html, /id="instructionsPreviewWrapper"/);
        assert.match(html, /class="instructions-toolbar"/);
        assert.match(html, /data-action="step"/);
        assert.match(html, /data-action="link"/);
    });

    test('Assessment, AdminController, and StudentController wire independent submission window', () => {
        const assessment = read('src/main/java/com/capstone/adproject/model/Assessment.java');
        assert.match(assessment, /submission_open_at/);
        assert.match(assessment, /submission_deadline/);
        assert.match(assessment, /getEffectiveSubmissionDeadline/);

        const adminCtrl = read('src/main/java/com/capstone/adproject/controller/AdminController.java');
        assert.match(adminCtrl, /@RequestParam\(value = "submissionOpenAt"/);
        assert.match(adminCtrl, /@RequestParam\(value = "submissionDeadline"/);
        assert.match(adminCtrl, /submissionDeadline\.isBefore\(submissionOpenAt\)/);

        const studentCtrl = read('src/main/java/com/capstone/adproject/controller/StudentController.java');
        assert.match(studentCtrl, /isSubmissionOpen\(assessment\)/);
        assert.match(studentCtrl, /isSubmissionNotYetOpen\(assessment\)/);
    });

    test('Peer/self comment anonymity is resolved live at render time and never leaks saved emails', () => {
        const studentCtrl = read('src/main/java/com/capstone/adproject/controller/StudentController.java');
        assert.match(studentCtrl, /resolveLiveCommentAnonymity\(comment\)/);
        assert.match(studentCtrl, /isSafeAnonymousLabel\(anonymousId\)/);
        assert.match(studentCtrl, /Boolean\.FALSE\.equals\(liveAnonymous\)/);

        const commentSvc = read('src/main/java/com/capstone/adproject/service/AssessmentCommentService.java');
        assert.match(commentSvc, /existing\.startsWith\("Teammate "\)/);
    });
});
