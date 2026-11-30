"""Small Pydantic v1/v2 compatibility surface used by the Android build.

The desktop application uses Pydantic v2.  Chaquopy cannot currently install
``pydantic-core`` from its Android package index, so the APK deliberately pins
the final Pydantic v1 release.  Keeping the compatibility layer here avoids a
fork of the business models and lets the same archive format run everywhere.
"""

from __future__ import annotations

from typing import Any, Callable

import pydantic


PYDANTIC_V2 = int(pydantic.VERSION.split(".", 1)[0]) >= 2

if PYDANTIC_V2:
    from pydantic import BaseModel, Field, field_validator, model_validator

    def list_field(*, min_length: int, max_length: int, **kwargs: Any) -> Any:
        """Return a list field with version-appropriate length constraints."""
        return Field(min_length=min_length, max_length=max_length, **kwargs)

else:  # pragma: no cover - exercised by the Android compatibility test job.
    from pydantic import BaseModel as _PydanticBaseModel
    from pydantic import Field, root_validator, validator

    class BaseModel(_PydanticBaseModel):
        """Expose the handful of Pydantic v2 methods used by the application."""

        @classmethod
        def model_validate(cls, value: Any) -> "BaseModel":
            return cls.parse_obj(value)

        @classmethod
        def model_validate_json(cls, value: str | bytes) -> "BaseModel":
            return cls.parse_raw(value)

        def model_dump(self, **kwargs: Any) -> dict[str, Any]:
            return self.dict(**kwargs)

        def model_dump_json(self, **kwargs: Any) -> str:
            return self.json(**kwargs)

        def model_copy(self, **kwargs: Any) -> "BaseModel":
            return self.copy(**kwargs)

        @property
        def model_fields_set(self) -> set[str]:
            return self.__fields_set__

    def _function(value: Any) -> Callable[..., Any]:
        return value.__func__ if isinstance(value, classmethod) else value

    def field_validator(*fields: str, mode: str = "after", **_: Any):
        """Translate the v2 field-validator decorator to Pydantic v1."""
        def decorate(function: Callable[..., Any]):
            return validator(*fields, pre=mode == "before", allow_reuse=True)(_function(function))
        return decorate

    def model_validator(*, mode: str):
        """Translate the two after-model validators used by this project."""
        if mode != "after":
            raise NotImplementedError("The compatibility layer only needs after validators")

        def decorate(function: Callable[..., Any]):
            raw = _function(function)

            @root_validator(pre=False, allow_reuse=True)
            def run_after(cls, values: dict[str, Any]) -> dict[str, Any]:
                instance = cls.construct(**values)
                result = raw(instance)
                if not isinstance(result, cls):
                    raise TypeError("after model validator must return the model instance")
                return dict(result.__dict__)

            return run_after

        return decorate

    def list_field(*, min_length: int, max_length: int, **kwargs: Any) -> Any:
        return Field(min_items=min_length, max_items=max_length, **kwargs)
