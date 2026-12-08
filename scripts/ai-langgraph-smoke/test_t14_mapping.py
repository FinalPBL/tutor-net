from __future__ import annotations

import unittest

from graph import (
    AdapterUnavailable,
    EligibleCandidate,
    ExplanationFallback,
    InvalidAdapterOutput,
    map_t14_result_to_t15,
)


OWNER = "trusted-owner"
CANDIDATE = EligibleCandidate(
    candidate_id="stable-candidate-7",
    passage="Synthetic math tutoring",
    subject="mathematics",
    grade="8",
    delivery_mode="online",
)
T14_EVIDENCE = {
    "schemaVersion": "tutornet.ai-llm-evidence.v1",
    "dataset": "tutornet.synthetic.v1",
    "evidence": [
        {
            "id": "stable-candidate-7:subject",
            "field": "subject",
            "value": "mathematics",
            "source": "opportunity",
            "revision": "synthetic-deadbeef",
            "provenanceTrust": "UNVERIFIED_SYNTHETIC",
        },
        {
            "id": "stable-candidate-7:grade",
            "field": "grade",
            "value": "8",
            "source": "opportunity",
            "revision": "synthetic-deadbeef",
            "provenanceTrust": "UNVERIFIED_SYNTHETIC",
        },
        {
            "id": "stable-candidate-7:delivery_mode",
            "field": "deliveryMode",
            "value": "online",
            "source": "opportunity",
            "revision": "synthetic-deadbeef",
            "provenanceTrust": "UNVERIFIED_SYNTHETIC",
        },
    ],
}
BINDINGS = {
    "stable-candidate-7:subject": {
        "candidate_id": "stable-candidate-7",
        "owner_id": OWNER,
        "field": "subject",
    },
    "stable-candidate-7:grade": {
        "candidate_id": "stable-candidate-7",
        "owner_id": OWNER,
        "field": "grade",
    },
    "stable-candidate-7:delivery_mode": {
        "candidate_id": "stable-candidate-7",
        "owner_id": OWNER,
        "field": "delivery_mode",
    },
}
VALID_T14_RESULT = {
    "schemaVersion": "tutornet.ai-llm-explanation.v1",
    "language": "en",
    "extraction": {
        "schemaVersion": "tutornet.ai-llm-extraction.v1",
        "subjects": ["mathematics"],
        "grades": ["8"],
        "deliveryModes": ["online"],
        "evidenceRefs": [
            "stable-candidate-7:subject",
            "stable-candidate-7:grade",
            "stable-candidate-7:delivery_mode",
        ],
    },
    "claims": [
        {
            "code": "SUBJECT",
            "value": "mathematics",
            "evidenceRefs": ["stable-candidate-7:subject"],
        },
        {
            "code": "GRADE",
            "value": "8",
            "evidenceRefs": ["stable-candidate-7:grade"],
        },
        {
            "code": "DELIVERY_MODE",
            "value": "online",
            "evidenceRefs": ["stable-candidate-7:delivery_mode"],
        },
    ],
    "fallback": {"used": False, "reason": None, "generator": None},
}
T14_FALLBACK_RESULT = {
    "schemaVersion": "tutornet.ai-llm-explanation.v1",
    "language": "en",
    "extraction": {
        "schemaVersion": "tutornet.ai-llm-extraction.v1",
        "subjects": ["mathematics"],
        "grades": ["8"],
        "deliveryModes": ["online"],
        "evidenceRefs": [
            "stable-candidate-7:delivery_mode",
            "stable-candidate-7:grade",
            "stable-candidate-7:subject",
        ],
    },
    "claims": [
        {
            "code": "DELIVERY_MODE",
            "value": "online",
            "evidenceRefs": ["stable-candidate-7:delivery_mode"],
        },
        {
            "code": "GRADE",
            "value": "8",
            "evidenceRefs": ["stable-candidate-7:grade"],
        },
        {
            "code": "SUBJECT",
            "value": "mathematics",
            "evidenceRefs": ["stable-candidate-7:subject"],
        },
    ],
    "fallback": {
        "used": True,
        "reason": "DEADLINE_EXCEEDED",
        "generator": "deterministic-v1",
    },
}


def strict_t14_double(result, evidence):
    if not isinstance(evidence, dict) or evidence.get("schemaVersion") != T14_EVIDENCE["schemaVersion"]:
        raise ValueError("synthetic strict T14 validator rejected evidence")
    evidence_by_id = {
        item["id"]: item for item in T14_EVIDENCE["evidence"]
        if item["id"] in {record.get("id") for record in evidence.get("evidence", [])}
    }
    if evidence != {
        **T14_EVIDENCE,
        "evidence": [record for record in T14_EVIDENCE["evidence"] if record["id"] in evidence_by_id],
    }:
        raise ValueError("synthetic strict T14 validator rejected evidence")
    field_to_array = {"subject": "subjects", "grade": "grades", "deliveryMode": "deliveryModes"}
    extraction = {
        "schemaVersion": "tutornet.ai-llm-extraction.v1",
        **{name: [] for name in field_to_array.values()},
        "evidenceRefs": list(evidence_by_id),
    }
    for record in evidence_by_id.values():
        values = extraction[field_to_array[record["field"]]]
        if record["value"] not in values:
            values.append(record["value"])
    grounded_claims = [
        claim for claim in VALID_T14_RESULT["claims"]
        if all(ref in evidence_by_id for ref in claim["evidenceRefs"])
    ]
    fallback = result.get("fallback") if isinstance(result, dict) else None
    if isinstance(fallback, dict) and fallback.get("used") is True:
        if evidence != T14_EVIDENCE or result != T14_FALLBACK_RESULT:
            raise ValueError("synthetic strict T14 validator rejected fallback")
        return result
    claims = result.get("claims") if isinstance(result, dict) else None
    if not isinstance(claims, list) or any(claim not in grounded_claims for claim in claims):
        raise ValueError("synthetic strict T14 validator rejected claims")
    expected = {
        **VALID_T14_RESULT,
        "extraction": extraction,
        "claims": claims,
        "fallback": fallback,
    }
    if (
        not isinstance(result, dict)
        or result != expected
    ):
        raise ValueError("synthetic strict T14 validator rejected input")
    if fallback != {"used": False, "reason": None, "generator": None}:
        raise ValueError("synthetic strict T14 validator rejected fallback")
    return result


class T14CandidateClaimMappingTests(unittest.TestCase):
    def map(self, result=VALID_T14_RESULT, **overrides):
        kwargs = {
            "result": result,
            "t14_evidence": T14_EVIDENCE,
            "evidence_bindings": BINDINGS,
            "candidates": [CANDIDATE],
            "ranked_candidate_ids": [CANDIDATE["candidate_id"]],
            "owner_id": OWNER,
            "authorized": True,
            "validate_result": strict_t14_double,
        }
        kwargs.update(overrides)
        return map_t14_result_to_t15(**kwargs)

    def test_strict_validated_citation_maps_to_stable_candidate_id(self):
        mapped = self.map()

        self.assertEqual(mapped["schema_version"], "tutornet.ai.recommendation-explanation.v1")
        self.assertEqual(mapped["claims"], [
            {
                "candidate_id": "stable-candidate-7",
                "field": "subject",
                "value": "mathematics",
                "evidence_ref": "stable-candidate-7:subject",
            },
            {
                "candidate_id": "stable-candidate-7",
                "field": "grade",
                "value": "8",
                "evidence_ref": "stable-candidate-7:grade",
            },
            {
                "candidate_id": "stable-candidate-7",
                "field": "delivery_mode",
                "value": "online",
                "evidence_ref": "stable-candidate-7:delivery_mode",
            },
        ])
        self.assertEqual(mapped["fallback"], {"used": False, "reason": None, "generator": None})

    def test_fixed_t14_evidence_refs_alias_to_one_ranked_candidate(self):
        fixed_evidence = {
            **T14_EVIDENCE,
            "evidence": [
                {**record, "id": fixed_id}
                for record, fixed_id in zip(T14_EVIDENCE["evidence"], ("e1", "e2", "e3"))
            ],
        }
        fixed_result = {
            **VALID_T14_RESULT,
            "extraction": {
                **VALID_T14_RESULT["extraction"],
                "evidenceRefs": ["e1", "e2", "e3"],
            },
            "claims": [
                {**claim, "evidenceRefs": [fixed_id]}
                for claim, fixed_id in zip(VALID_T14_RESULT["claims"], ("e1", "e2", "e3"))
            ],
        }

        def validate_fixed(result, evidence):
            if result != fixed_result or evidence != fixed_evidence:
                raise ValueError("fixed completion fixture rejected")
            return result

        fixed_bindings = {
            fixed_id: {**BINDINGS[record["id"]], "field": field}
            for fixed_id, record, field in zip(
                ("e1", "e2", "e3"),
                T14_EVIDENCE["evidence"],
                ("subject", "grade", "delivery_mode"),
            )
        }
        mapped = self.map(
            result=fixed_result,
            t14_evidence=fixed_evidence,
            evidence_bindings=fixed_bindings,
            validate_result=validate_fixed,
        )
        self.assertEqual([claim["evidence_ref"] for claim in mapped["claims"]], [
            "stable-candidate-7:subject",
            "stable-candidate-7:grade",
            "stable-candidate-7:delivery_mode",
        ])

    def test_subset_of_required_candidate_claims_is_rejected(self):
        incomplete = {**VALID_T14_RESULT, "claims": VALID_T14_RESULT["claims"][:2]}
        with self.assertRaises(InvalidAdapterOutput):
            self.map(incomplete)

    def test_missing_required_typed_field_binding_is_rejected_even_when_t14_fact_is_optional(self):
        partial_evidence = {
            **T14_EVIDENCE,
            "evidence": [
                record for record in T14_EVIDENCE["evidence"]
                if record["field"] != "grade"
            ],
        }
        partial_result = {
            **VALID_T14_RESULT,
            "extraction": {
                **VALID_T14_RESULT["extraction"],
                "grades": [],
                "evidenceRefs": [
                    ref for ref in VALID_T14_RESULT["extraction"]["evidenceRefs"]
                    if not ref.endswith(":grade")
                ],
            },
            "claims": [claim for claim in VALID_T14_RESULT["claims"] if claim["code"] != "GRADE"],
        }
        partial_bindings = {
            key: value for key, value in BINDINGS.items() if not key.endswith(":grade")
        }
        with self.assertRaises(InvalidAdapterOutput):
            self.map(
                partial_result,
                t14_evidence=partial_evidence,
                evidence_bindings=partial_bindings,
            )

    def test_owner_mismatch_is_rejected(self):
        bad_bindings = {
            "stable-candidate-7:subject": {
                **BINDINGS["stable-candidate-7:subject"],
                "owner_id": "other-owner",
            }
        }

        with self.assertRaises(InvalidAdapterOutput):
            self.map(evidence_bindings=bad_bindings)

    def test_unauthorized_mapping_is_rejected(self):
        with self.assertRaises(InvalidAdapterOutput):
            self.map(authorized=False)

    def test_evidence_id_must_encode_the_stable_candidate_and_field(self):
        changed_binding = {
            "stable-candidate-7:subject": {
                **BINDINGS["stable-candidate-7:subject"],
                "candidate_id": "other-stable-id",
            }
        }
        with self.assertRaises(InvalidAdapterOutput):
            self.map(evidence_bindings=changed_binding)

    def test_unranked_candidate_or_mismatched_claim_value_is_rejected(self):
        with self.assertRaises(InvalidAdapterOutput):
            self.map(ranked_candidate_ids=[])

        wrong_value = {
            **VALID_T14_RESULT,
            "claims": [{**VALID_T14_RESULT["claims"][0], "value": "Other"}],
        }
        with self.assertRaises(InvalidAdapterOutput):
            self.map(wrong_value)

    def test_absent_citation_is_rejected(self):
        no_citation = {
            **VALID_T14_RESULT,
            "claims": [{**VALID_T14_RESULT["claims"][0], "evidenceRefs": []}],
        }
        with self.assertRaises(InvalidAdapterOutput):
            self.map(no_citation)

    def test_validator_rejection_fails_closed(self):
        def rejects(_result, _evidence):
            raise ValueError("private validation details")

        with self.assertRaises(InvalidAdapterOutput) as raised:
            self.map(validate_result=rejects)
        self.assertNotIn("private", str(raised.exception))

    def test_malformed_candidate_and_binding_ids_fail_closed(self):
        with self.assertRaises(InvalidAdapterOutput):
            self.map(candidates=[["unhashable-id"]])
        with self.assertRaises(InvalidAdapterOutput):
            self.map(evidence_bindings={None: {}})
        malformed = {"stable-candidate-7:subject": {
            "candidate_id": [], "owner_id": OWNER, "field": "subject",
        }}
        with self.assertRaises(InvalidAdapterOutput):
            self.map(evidence_bindings=malformed)

    def test_t14_fallback_selects_existing_t15_fallback_reason(self):
        with self.assertRaises(ExplanationFallback) as raised:
            self.map(T14_FALLBACK_RESULT)
        self.assertEqual(raised.exception.reason, "TIMEOUT")


if __name__ == "__main__":
    unittest.main()
