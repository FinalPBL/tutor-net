"""One-candidate bridge for the pinned, fixed-shape T14 completion adapter."""

from __future__ import annotations

import hashlib
from collections.abc import Callable

from graph import (
    EligibleCandidate,
    InvalidAdapterOutput,
    map_t14_result_to_t15,
)

T14_OUTPUT_SCHEMA_SHA256 = "26928860fbc03882d604a9d91aba0fda0c509c7a57ccee0636fea2a24ae4a996"
T14_RUNTIME_SHA256 = "f0c2e6efc8b4c31448561d84df1c33285704720fcc26a220d8d4e02cec5a32fe"
T14_MODEL_SHA256 = "9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031"
T14_COMPLETION_SHA256 = "6bdda6e59cad9e9ee09756829d7efbd4a72c00713f777180f9bca27464359b68"
T14_EXPLANATION_SCHEMA = "tutornet.ai-llm-explanation.v1"
T14_EVIDENCE_SCHEMA = "tutornet.ai-llm-evidence.v1"
T14_ENVELOPE_SCHEMA = "tutornet.ai-llm-local-smoke.v1"

_FIXED_FIELDS = (
    ("e1", "subject", "subject", "mathematics"),
    ("e2", "grade", "grade", "8"),
    ("e3", "delivery_mode", "deliveryMode", "online"),
)


class T14CompletionAdapter:
    """Call the exact injected T14 adapter, then bind its fixed IDs to one ranked owner fact."""

    def __init__(
        self,
        *,
        run_t14: Callable[..., object],
        build_prompt: Callable[[object], str],
        validate_result: Callable[[object, object], dict[str, object]],
    ) -> None:
        self.__run_t14 = run_t14
        self.__build_prompt = build_prompt
        self.__validate_result = validate_result

    def explain(
        self,
        *,
        owner_id: str,
        authorized: bool,
        evidence: list[EligibleCandidate],
        ranked_candidate_ids: list[str],
    ) -> dict[str, object]:
        if (
            authorized is not True
            or not isinstance(owner_id, str)
            or not 0 < len(owner_id.strip()) <= 128
            or owner_id != owner_id.strip()
            or not isinstance(evidence, list)
            or len(evidence) != 1
            or not isinstance(evidence[0], dict)
            or not isinstance(ranked_candidate_ids, list)
            or ranked_candidate_ids != [evidence[0].get("candidate_id")]
        ):
            raise InvalidAdapterOutput()

        candidate = evidence[0]
        candidate_id = candidate.get("candidate_id")
        if not isinstance(candidate_id, str) or not 1 <= len(candidate_id) <= 80:
            raise InvalidAdapterOutput()
        if any(candidate.get(field) != expected for _, field, _, expected in _FIXED_FIELDS):
            raise InvalidAdapterOutput()

        t14_evidence = {
            "schemaVersion": T14_EVIDENCE_SCHEMA,
            "dataset": "tutornet.synthetic.v1",
            "evidence": [
                {
                    "id": evidence_id,
                    "field": t14_field,
                    "value": expected_value,
                    "source": "opportunity",
                    "revision": "a1b2c3d",
                    "provenanceTrust": "UNVERIFIED_SYNTHETIC",
                }
                for evidence_id, _, t14_field, expected_value in _FIXED_FIELDS
            ],
        }
        bindings = {
            evidence_id: {
                "candidate_id": candidate_id,
                "owner_id": owner_id,
                "field": t15_field,
            }
            for evidence_id, t15_field, _, _ in _FIXED_FIELDS
        }

        try:
            prompt = self.__build_prompt(t14_evidence)
            if not isinstance(prompt, str) or len(prompt.encode("utf-8")) > 64 * 1024:
                raise InvalidAdapterOutput()
            prompt_sha256 = hashlib.sha256(prompt.encode("utf-8")).hexdigest()
        except InvalidAdapterOutput:
            raise
        except Exception:
            raise InvalidAdapterOutput() from None
        envelope = self.__run_t14(evidence=t14_evidence)
        result = self.__validated_output(envelope, prompt_sha256)
        return map_t14_result_to_t15(
            result=result,
            t14_evidence=t14_evidence,
            evidence_bindings=bindings,
            candidates=evidence,
            ranked_candidate_ids=ranked_candidate_ids,
            owner_id=owner_id,
            authorized=authorized,
            validate_result=self.__validate_result,
        )

    def __validated_output(self, envelope: object, prompt_sha256: str) -> dict[str, object]:
        if (
            not isinstance(envelope, dict)
            or set(envelope) != {"schemaVersion", "validatedModelOutput", "deterministicFallback", "receipt"}
            or envelope.get("schemaVersion") != T14_ENVELOPE_SCHEMA
        ):
            raise InvalidAdapterOutput()
        receipt = envelope.get("receipt")
        if (
            not isinstance(receipt, dict)
            or receipt.get("schemaVersion") != "tutornet.ai-llm-local-smoke-receipt.v1"
            or receipt.get("expectedRuntime") != "llama.cpp"
            or receipt.get("expectedRuntimeVersion") != "b13040"
            or receipt.get("runtimeArchiveSha256") != T14_RUNTIME_SHA256
            or receipt.get("modelArtifactSha256") != T14_MODEL_SHA256
            or receipt.get("runtimeExecutableSha256") != T14_COMPLETION_SHA256
            or receipt.get("modelOutputSchemaSha256") != T14_OUTPUT_SCHEMA_SHA256
            or receipt.get("promptSha256") != prompt_sha256
        ):
            raise InvalidAdapterOutput()

        outcome = receipt.get("outcome")
        model_output = envelope.get("validatedModelOutput")
        fallback = envelope.get("deterministicFallback")
        if outcome == "VALIDATED":
            if (
                not isinstance(model_output, dict)
                or fallback is not None
                or receipt.get("modelResultSchemaVersion") != T14_EXPLANATION_SCHEMA
                or receipt.get("fallbackSchemaVersion") is not None
                or receipt.get("fallbackReason") is not None
            ):
                raise InvalidAdapterOutput()
            return model_output
        if outcome == "FALLBACK":
            fallback_metadata = fallback.get("fallback") if isinstance(fallback, dict) else None
            if (
                model_output is not None
                or not isinstance(fallback, dict)
                or not isinstance(fallback_metadata, dict)
                or receipt.get("modelResultSchemaVersion") is not None
                or receipt.get("fallbackSchemaVersion") != T14_EXPLANATION_SCHEMA
                or receipt.get("fallbackReason") != fallback_metadata.get("reason")
            ):
                raise InvalidAdapterOutput()
            if fallback_metadata.get("used") is not True:
                raise InvalidAdapterOutput()
            reason = fallback_metadata.get("reason")
            if reason not in {"INVALID_OUTPUT", "PROVIDER_UNAVAILABLE", "DEADLINE_EXCEEDED"}:
                raise InvalidAdapterOutput()
            return fallback
        raise InvalidAdapterOutput()
