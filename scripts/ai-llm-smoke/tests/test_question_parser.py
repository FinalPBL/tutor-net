import sys
import unittest
from pathlib import Path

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
        phrase, evidence = parser.parse_request('{"question":"  Học trực tuyến?  "}'.encode())
        self.assertEqual((phrase, evidence), ("học trực tuyến?", "trực tuyến"))
        response = parser.validate_completion(
            '{"deliveryMode":"ONLINE","evidence":"trực tuyến"}'.encode()
            + b" [end of text]\r\n\r\n\r\n",
            evidence,
        )
        self.assertEqual(response, "ONLINE")

    def test_unknown_and_sensitive_questions_are_rejected_before_inference(self):
        for question in (
            b'{"question":"online for 20 dollars"}',
            b'{"question":"online","userId":"private"}',
            b'{"question":"online","question":"offline"}',
            b'{"question":"online for alice@example.com"}',
        ):
            with self.subTest(question=question), self.assertRaises(ValueError):
                parser.parse_request(question)

    def test_requires_exact_evidence_and_mode_and_single_json_document(self):
        for output in (
            b'{"deliveryMode":"OFFLINE","evidence":"online"}',
            b'{"deliveryMode":"ONLINE","evidence":"offline"}',
            b'{"deliveryMode":"ONLINE","evidence":"online","extra":true}',
            b'{"deliveryMode":"ONLINE","evidence":"online"} {}',
            b'{"deliveryMode":"OFFLINE","deliveryMode":"ONLINE","evidence":"online"}',
        ):
            with self.subTest(output=output), self.assertRaises(ValueError):
                parser.validate_completion(output, "online")
