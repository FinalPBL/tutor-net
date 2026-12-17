import json
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import question_parser as parser


class QuestionParserTest(unittest.TestCase):
    def test_product_invocation_uses_file_transport_and_typed_schema(self):
        command = parser.runtime.build_command(
            Path("llama-completion.exe"), Path("pinned.gguf"), Path("private-prompt.txt"),
            output_schema=parser.OUTPUT_SCHEMA,
        )
        self.assertEqual(command[3:5], ["--file", "private-prompt.txt"])
        self.assertNotIn("-p", command)
        self.assertEqual(command[-2:], ["--json-schema", parser.OUTPUT_SCHEMA])

    def test_delivery_question_and_exact_windows_framing(self):
        phrase, evidence, canonical_mode = parser.parse_request(
            '{"question":"  Học trực tuyến?  ","opportunityMode":"BOTH"}'.encode()
        )
        self.assertEqual((phrase, evidence, canonical_mode), ("học trực tuyến?", "trực tuyến", "BOTH"))
        response = parser.validate_completion(
            ('{"deliveryMode":"ONLINE","evidence":"trực tuyến","opportunityMode":"BOTH",'
             '"opportunityEvidence":"opportunity.deliveryMode"}').encode()
            + b" [end of text]\r\n\r\n\r\n",
            evidence,
            canonical_mode,
        )
        self.assertEqual(response, "ONLINE")

    def test_generation_schema_pins_evidence_to_the_matched_source_phrase(self):
        phrase, evidence, opportunity_mode = parser.parse_request(
            b'{"question":"prefer offline","opportunityMode":"BOTH"}'
        )
        self.assertEqual(evidence, "offline")
        self.assertIn(evidence, phrase)
        canonical = {
            "deliveryMode": "OFFLINE", "evidence": evidence, "opportunityMode": opportunity_mode,
            "opportunityEvidence": parser.OPPORTUNITY_EVIDENCE,
        }
        with patch.object(parser.runtime, "run_bounded_process", return_value={
            "failureCode": None, "stdout": json.dumps(canonical).encode(),
        }) as invoke:
            self.assertEqual(
                parser.ask_model(Path("llama-completion.exe"), Path("pinned.gguf"), phrase, evidence, opportunity_mode),
                "OFFLINE",
            )
        command = invoke.call_args.args[0]
        schema = json.loads(command[command.index("--json-schema") + 1])
        for substitute in ("in person", "online", "face to face"):
            with self.subTest(substitute=substitute), self.assertRaises(ValueError):
                parser.validate_completion(
                    json.dumps({**canonical, "evidence": substitute}).encode(), evidence, opportunity_mode,
                )
        self.assertEqual(schema["properties"]["evidence"]["enum"], [evidence])

    def test_unknown_and_sensitive_questions_are_rejected_before_inference(self):
        for question in (
            b'{"question":"online for 20 dollars","opportunityMode":"BOTH"}',
            b'{"question":"online","opportunityMode":"BOTH","userId":"private"}',
            b'{"question":"online","question":"offline","opportunityMode":"BOTH"}',
            b'{"question":"online for alice@example.com","opportunityMode":"BOTH"}',
            b'{"question":"online"}',
            b'{"question":"online","opportunityMode":"OFFLINE"}',
            b'{"question":"online","opportunityMode":"HYBRID"}',
        ):
            with self.subTest(question=question), self.assertRaises(ValueError):
                parser.parse_request(question)

    def test_requires_exact_evidence_and_mode_and_single_json_document(self):
        canonical = (b'{"deliveryMode":"ONLINE","evidence":"online","opportunityMode":"BOTH",'
                     b'"opportunityEvidence":"opportunity.deliveryMode"}')
        for output in (canonical.replace(b'"ONLINE"', b'"OFFLINE"'),
                       canonical.replace(b'"online"', b'"offline"'),
                       canonical.replace(b'"BOTH"', b'"ONLINE"'),
                       canonical.replace(b'opportunity.deliveryMode', b'other.deliveryMode'),
                       canonical[:-1] + b',"extra":true}',
                       canonical + b' {}',
                       canonical.replace(b'"deliveryMode":', b'"deliveryMode":"OFFLINE","deliveryMode":')):
            with self.subTest(output=output), self.assertRaises(ValueError):
                parser.validate_completion(output, "online", "BOTH")
