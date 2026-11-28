"""
轻量考研知识库检索（RAG 雏形）：
支持内置考研高频方法/考点片段，以及动态追加用户自定义笔记（持久化在 data/notes.json）。
"""
from __future__ import annotations

import json
import re
from pathlib import Path
from typing import List, Dict

DATA_FILE = Path(__file__).parent / "data" / "notes.json"

DEFAULT_NOTES: List[Dict[str, str]] = [
    {
        "subject": "数学",
        "title": "考研数学提分核心策略",
        "content": "高数占分最高（约56%-60%），中值定理、多元微分、二重积分、微分方程与级数是高频大题。刷真题至少二刷，每道错题必须不看答案独立重算一遍，标出卡壳的定理触发条件。"
    },
    {
        "subject": "英语",
        "title": "考研英语阅读与作文高分要点",
        "content": "英语一/二阅读占40分，坚持精读近15年真题，长难句先抓主谓宾再剥离从句；作文模板要避免烂大街句式，每段至少1个非谓语或定语从句，并替换 think/important 等基础词。"
    },
    {
        "subject": "政治",
        "title": "考研政治阶段复习节奏",
        "content": "前期重点突破选择题（马原逻辑理解+史纲时间线+毛中特/新思想会议考点），11月后结合肖八肖四集中刷选择题与背诵分析题核心采分点，切忌前期盲目背大题。"
    },
    {
        "subject": "专业课",
        "title": "专业课真题与艾宾浩斯背诵法",
        "content": "专业课分值150分（或300分）决定上限，优先吃透目标院校历年真题出题风格；名词解释与简答题用艾宾浩斯1/2/4/7/15天滚动背诵，用关键词框架复述而非逐字死记。"
    },
]


class KnowledgeBase:
    def __init__(self) -> None:
        DATA_FILE.parent.mkdir(parents=True, exist_ok=True)
        if not DATA_FILE.exists():
            self._save(DEFAULT_NOTES)

    def _load(self) -> List[Dict[str, str]]:
        try:
            return json.loads(DATA_FILE.read_text(encoding="utf-8"))
        except Exception:
            return list(DEFAULT_NOTES)

    def _save(self, items: List[Dict[str, str]]) -> None:
        DATA_FILE.write_text(
            json.dumps(items, ensure_ascii=False, indent=2), encoding="utf-8"
        )

    def count(self) -> int:
        return len(self._load())

    def list_all(self) -> List[Dict[str, str]]:
        return self._load()

    def add_note(self, subject: str, title: str, content: str) -> int:
        items = self._load()
        items.append({
            "subject": subject.strip() or "综合",
            "title": title.strip(),
            "content": content.strip(),
        })
        self._save(items)
        return len(items)

    def delete_note(self, index: int) -> int:
        items = self._load()
        if 0 <= index < len(items):
            items.pop(index)
            self._save(items)
        return len(items)

    def search(self, query: str, top_k: int = 2) -> List[Dict[str, str]]:
        q = (query or "").strip().lower()
        if not q:
            return []
        tokens = [t for t in re.findall(r"[\u4e00-\u9fa5]{2,}|[a-zA-Z0-9]+", q)]
        # 同时加入单字匹配兜底
        scored = []
        for item in self._load():
            blob = f"{item['subject']} {item['title']} {item['content']}".lower()
            score = 0
            if item["subject"].lower() in q:
                score += 5
            for t in tokens:
                if t in blob:
                    score += 3
            for ch in set(q):
                if "\u4e00" <= ch <= "\u9fa5" and ch in blob:
                    score += 0.2
            if score >= 2.0:
                scored.append((score, item))
        scored.sort(key=lambda x: x[0], reverse=True)
        return [x[1] for x in scored[:top_k]]
