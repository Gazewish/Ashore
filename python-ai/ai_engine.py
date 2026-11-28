"""
研岸 Python AI 推理引擎：
- 支持环境变量或单次请求动态覆盖 LLM_BASE_URL / LLM_API_KEY / LLM_MODEL
- 结合考研知识库检索（RAG）+ Android 上传的真实备考上下文生成回答
- 自动抽取结构化任务清单（suggested_tasks），供 Android 一键导入「今日任务」
"""
from __future__ import annotations

import os
import re
from typing import Any, Dict, List, Optional, Tuple

import httpx

from knowledge_base import KnowledgeBase

DEFAULT_BASE_URL = "https://api.deepseek.com/v1"
DEFAULT_MODEL = "deepseek-chat"


def extract_action_tasks(reply: str) -> List[str]:
    tasks: List[str] = []
    if not reply:
        return tasks
    for raw in reply.splitlines():
        line = raw.strip()
        if re.match(r"^([1-9][.、)）]|[-•*])\s*.+", line):
            cleaned = re.sub(r"^([1-9][.、)）]|[-•*])\s*", "", line).replace("**", "").strip()
            if len(cleaned) >= 4:
                if len(cleaned) > 48:
                    cleaned = cleaned[:48] + "…"
                tasks.append(cleaned)
        if len(tasks) >= 5:
            break
    return tasks


class AiEngine:
    def __init__(self, kb: KnowledgeBase) -> None:
        self.kb = kb

    def resolve_config(
        self,
        api_key: YOUR_SECRET_HERE = None,
        base_url: Optional[str] = None,
        model: Optional[str] = None,
    ) -> Tuple[str, str, str]:
        key = (api_key or os.getenv("LLM_API_KEY") or "").strip()
        url = (base_url or os.getenv("LLM_BASE_URL") or DEFAULT_BASE_URL).strip().rstrip("/")
        mdl = (model or os.getenv("LLM_MODEL") or DEFAULT_MODEL).strip()
        return url, key, mdl

    async def chat(
        self,
        message: str,
        study_context: str = "",
        history: Optional[List[Dict[str, str]]] = None,
        api_key: YOUR_SECRET_HERE = None,
        base_url: Optional[str] = None,
        model: Optional[str] = None,
    ) -> Dict[str, Any]:
        refs = self.kb.search(message, top_k=2)
        ref_text = "\n".join(
            f"- [{r['subject']}] {r['title']}：{r['content']}" for r in refs
        )
        url, key, mdl = self.resolve_config(api_key, base_url, model)

        if key:
            try:
                reply = await self._call_openai_compatible(
                    url, key, mdl, message, study_context, ref_text, history or []
                )
                return {
                    "reply": reply,
                    "mode": "python-llm-online",
                    "model": mdl,
                    "suggested_tasks": extract_action_tasks(reply),
                    "retrieved_refs": [r["title"] for r in refs],
                }
            except Exception as exc:
                fallback = (
                    self._local_smart_reply(message, study_context, refs)
                    + f"\n\n（注：Python AI 服务调用在线大模型失败：{exc}，已自动降级为本地知识库分析）"
                )
                return {
                    "reply": fallback,
                    "mode": "python-rag-fallback",
                    "model": "local-rag",
                    "suggested_tasks": extract_action_tasks(fallback),
                    "retrieved_refs": [r["title"] for r in refs],
                }

        local_reply = self._local_smart_reply(message, study_context, refs)
        return {
            "reply": local_reply,
            "mode": "python-rag-local",
            "model": "local-rag",
            "suggested_tasks": extract_action_tasks(local_reply),
            "retrieved_refs": [r["title"] for r in refs],
        }

    async def _call_openai_compatible(
        self,
        base_url: str,
        api_key: str,
        model: str,
        message: str,
        study_context: str,
        ref_text: str,
        history: List[Dict[str, str]],
    ) -> str:
        system_prompt = (
            "你是「研岸」App 的专属考研智能体「小岸」，由 Spring Boot + Python AI 微服务驱动。\n"
            "原则：\n"
            "1. 回答必须务实、具体、符合考研实际，拒绝假大空；\n"
            "2. 结合用户的真实备考画像与参考知识库给出针对性建议；\n"
            "3. 若涉及复习计划，请用简洁的「1. ...」「2. ...」清单列出，便于客户端一键导入今日任务；\n"
            "4. 控制在 450 字以内，条理清晰。\n\n"
            f"【用户当前备考画像】\n{study_context or '暂无上报数据'}\n"
        )
        if ref_text:
            system_prompt += f"\n【命中考研知识库】\n{ref_text}\n"

        messages: List[Dict[str, str]] = [{"role": "system", "content": system_prompt}]
        for item in history[-8:]:
            role = "user" if item.get("role") == "user" else "assistant"
            content = (item.get("content") or "").strip()
            if content:
                messages.append({"role": role, "content": content})
        messages.append({"role": "user", "content": message})

        payload = {
            "model": model,
            "temperature": 0.65,
            "messages": messages,
        }
        headers = {
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        }
        async with httpx.AsyncClient(timeout=45.0) as client:
            resp = await client.post(
                f"{base_url}/chat/completions", json=payload, headers=headers
            )
            if resp.status_code < 200 or resp.status_code >= 300:
                raise RuntimeError(f"HTTP {resp.status_code}: {resp.text[:200]}")
            data = resp.json()
            choices = data.get("choices") or []
            if not choices:
                raise RuntimeError("大模型未返回有效 choices")
            return (choices[0].get("message", {}).get("content") or "").strip()

    def _local_smart_reply(
        self, message: str, study_context: str, refs: List[Dict[str, str]]
    ) -> str:
        q = (message or "").strip()
        parts: List[str] = ["【已由 Spring Boot → Python AI 服务处理】"]

        if any(k in q for k in ("计划", "安排", "明日", "明天")):
            parts.append(
                "结合你的备考画像，为你排布明天可直接执行的 4 段复习计划：\n"
                "1. 上午 90 分钟专注：优先攻克数学或专业课高分真题大题\n"
                "2. 下午 45 分钟专注：精读 2 篇考研英语真题阅读并整理长难句\n"
                "3. 下午 25 分钟专注：刷 30 道政治选择题并回看错题考点\n"
                "4. 晚间 20 分钟：清完今日艾宾浩斯复习卡并记录 1 条复盘"
            )
        elif any(k in q for k in ("诊断", "偏科", "进度", "分析")):
            parts.append("已收到你的实时备考数据：\n" + (study_context.strip() or "（当前暂无数据）"))
            parts.append(
                "建议动作：\n"
                "1. 优先给近 14 天专注时长最低的核心拉分科（数学/专业课）补足 1 个 45 分钟番茄钟\n"
                "2. 保持英语每日真题手感，避免连续断档超过 2 天\n"
                "3. 模考后把错因写入艾宾浩斯复习本，48 小时内不看答案重做"
            )
        elif any(k in q for k in ("作文", "英语", "翻译", "长难句")):
            parts.append(
                "考研英语精批与自检清单：\n"
                "1. 先查时态、三单与主谓一致，清零基础语法扣分\n"
                "2. 替换高频基础词（如 think→maintain，important→pivotal）\n"
                "3. 每段至少加入 1 个非谓语或定语从句提升句式得分\n"
                "4. 配置 LLM_API_KEY 后可直接贴英文全文逐句改写并打分"
            )
        else:
            parts.append(f"已收到你的问题：「{q}」。")

        if refs:
            ref_lines = "\n".join(
                f"· [{r['subject']}] {r['title']}：{r['content']}" for r in refs
            )
            parts.append("命中考研知识库参考：\n" + ref_lines)

        parts.append(
            "提示：在 Python 服务环境变量或 App「配置 AI」填入 DeepSeek / 通义千问 Key，即可开启完整在线大模型深度解题。"
        )
        return "\n\n".join(parts)
