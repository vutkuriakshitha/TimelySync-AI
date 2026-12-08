import argparse
import logging

import pandas as pd

from sklearn.ensemble import RandomForestClassifier
from sklearn.metrics import accuracy_score, roc_auc_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline

from app.database import load_outcome_feedback, save_training_dataset
from app.training.common import FEATURE_COLUMNS, build_preprocessor, save_artifact
from app.training.data_generator import generate_task_samples

logger = logging.getLogger("ai-service.train.failure")

MODEL_VERSION = "failure-rf-v1"


# Don't mix in real outcomes until there are enough to matter.
MIN_REAL_ROWS = 200


def _real_outcomes() -> pd.DataFrame:
    """Real task outcomes from ai_outcome_feedback, shaped like the synthetic data."""
    rows = load_outcome_feedback()
    if not rows:
        return pd.DataFrame(columns=FEATURE_COLUMNS + ["missed"])
    df = pd.DataFrame(rows)
    df = df.dropna(subset=FEATURE_COLUMNS + ["completedOnTime"])
    df["missed"] = ~df["completedOnTime"].astype(bool)
    return df[FEATURE_COLUMNS + ["missed"]]


def train(use_feedback: bool = False):
    df = generate_task_samples(n=6000)
    X = df[FEATURE_COLUMNS]
    y = df["missed"]

    X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.2, random_state=42, stratify=y)

    real_rows = 0
    real_metrics = {}
    if use_feedback:
        real = _real_outcomes()
        real_rows = len(real)
        if real_rows >= MIN_REAL_ROWS:
            # Hold back 30% of the real outcomes to measure real-world accuracy.
            real_train, real_test = train_test_split(real, test_size=0.3, random_state=42)
            X_train = pd.concat([X_train, real_train[FEATURE_COLUMNS]], ignore_index=True)
            y_train = pd.concat([y_train, real_train["missed"]], ignore_index=True)
            logger.info("Added %d real outcomes to training data", len(real_train))
        else:
            logger.info("Only %d real outcomes (need %d); training on synthetic data only",
                        real_rows, MIN_REAL_ROWS)
            real_test = None
    else:
        real_test = None

    pipeline = Pipeline(steps=[
        ("preprocess", build_preprocessor()),
        ("classifier", RandomForestClassifier(n_estimators=160, max_depth=9, min_samples_leaf=4, random_state=42)),
    ])
    pipeline.fit(X_train, y_train)

    preds = pipeline.predict(X_test)
    probs = pipeline.predict_proba(X_test)[:, 1]
    acc = accuracy_score(y_test, preds)
    auc = roc_auc_score(y_test, probs)
    logger.info("Failure model trained - synthetic test accuracy=%.3f auc=%.3f", acc, auc)
    if real_test is not None and len(real_test) > 0:
        real_metrics = {"real_accuracy": accuracy_score(real_test["missed"], pipeline.predict(real_test[FEATURE_COLUMNS]))}
        logger.info("Accuracy on held-back real outcomes=%.3f", real_metrics["real_accuracy"])

    save_artifact("failure_model", {
        "pipeline": pipeline,
        "version": MODEL_VERSION,
        "feature_columns": FEATURE_COLUMNS,
        "metrics": {"accuracy": acc, "auc": auc, **real_metrics},
        "real_training_rows": real_rows if real_rows >= MIN_REAL_ROWS else 0,
    })
    save_training_dataset(MODEL_VERSION, len(X_train) + len(X_test), FEATURE_COLUMNS)
    return {"accuracy": acc, "auc": auc, "samples": len(df), "real_rows": real_rows, **real_metrics}


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO)
    parser = argparse.ArgumentParser(description="Train the failure-risk model")
    parser.add_argument("--with-feedback", action="store_true",
                        help="also train on real task outcomes stored in MongoDB (needs MONGODB_URI)")
    print(train(use_feedback=parser.parse_args().with_feedback))
