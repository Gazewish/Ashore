"""
研岸 Python FastAPI AI 微服务入口（默认端口 8001）。
只专注 AI 推理与考研知识库 RAG，由 Spring Boot 后端统一网关调用。
"""
from __future__ import annotations

import os
from pathlib import Path
from typing import List, Optional

from fastapi import FastAPI, HTTPException
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

from ai_engine import AiEngine
from knowledge_base import KnowledgeBase

BASE_DIR = Path(__file__).parent
STATIC_DIR = BASE_DIR / "static"

tags_metadata = [
    {"name": "系统状态", "description": "查看 Python AI 服务运行状态、大模型配置与知识库概况"},
    {"name": "AI 考研智能体", "description": "结合用户备考画像与考研知识库进行问答、偏科诊断与计划生成"},
    {"name": "考研知识库 (RAG)", "description": "查看、新增与删除考研各科知识片段，供智能体检索引用"},
]

app = FastAPI(
    title="研岸 · Python AI 微服务",
    description="面向考研备考应用「研岸（Ashore）」的独立 AI 推理与考研知识库（RAG）微服务，由 Spring Boot 后端统一网关转发调用。",
    version="1.0.0",
    openapi_tags=tags_metadata,
    root_path=os.getenv("ROOT_PATH", ""),
)

kb = KnowledgeBase()
engine = AiEngine(kb)

ALLOWED_ASSETS = {
    "mascot_normal.png",
    "mascot_proud.png",
    "mascot_hype.png",
    "mascot_tired.png",
    "mascot_idle.png",
}


@app.get("/assets/{filename}", include_in_schema=False)
@app.get("/static/assets/{filename}", include_in_schema=False)
async def serve_mascot_asset(filename: str):
    if filename not in ALLOWED_ASSETS:
        raise HTTPException(status_code=404, detail="资源不存在")
    path = STATIC_DIR / "assets" / filename
    if not path.is_file():
        raise HTTPException(status_code=404, detail="文件不存在")
    return FileResponse(path, media_type="image/png")


class HistoryItem(BaseModel):
    role: str = Field(..., description="消息角色：user（用户）或 assistant（小岸）", examples=["user"])
    content: str = Field(..., description="历史消息文本内容", examples=["我最近数学投入时间偏少怎么办？"])


class ChatRequest(BaseModel):
    message: str = Field(..., min_length=1, description="用户输入的问题或指令", examples=["结合我的进度帮我排明天的复习计划"])
    study_context: str = Field("", description="由 Android / Spring 上报的用户实时备考画像（倒计时、各科时长、模考分差等）")
    history: List[HistoryItem] = Field(default_factory=list, description="最近多轮历史对话上下文")
    api_key: YOUR_SECRET_HERE = Field(None, description="可选：单次请求动态透传的大模型 API Key（留空则读取服务端环境变量或走本地 RAG）")
    base_url: Optional[str] = Field(None, description="可选：兼容 OpenAI 接口的 Base URL", examples=["https://api.deepseek.com/v1"])
    model: Optional[str] = Field(None, description="可选：模型名称", examples=["deepseek-chat"])


class ChatResponse(BaseModel):
    reply: str = Field(..., description="小岸生成的完整中文回答")
    mode: str = Field(..., description="本次推理模式：python-llm-online（在线大模型）或 python-rag-local（本地知识库策略）")
    model: str = Field(..., description="实际使用的模型名称")
    suggested_tasks: List[str] = Field(default_factory=list, description="从回答中自动抽取的可执行任务清单，供 Android 一键导入今日任务")
    retrieved_refs: List[str] = Field(default_factory=list, description="本次回答命中的考研知识库标题列表")


class KnowledgeAddRequest(BaseModel):
    subject: str = Field("综合", description="所属科目：政治 / 英语 / 数学 / 专业课 / 综合", examples=["政治"])
    title: str = Field(..., min_length=1, description="知识卡片标题", examples=["马原辩证法三大规律速记"])
    content: str = Field(..., min_length=1, description="具体知识点、解题思路或记忆口诀内容")


@app.get("/", include_in_schema=False)
async def dashboard():
    return FileResponse(STATIC_DIR / "index.html")


@app.get(
    "/health",
    tags=["系统状态"],
    summary="服务健康检查",
    description="返回 Python AI 微服务运行状态、是否已配置在线大模型 Key 以及当前知识库条目数。",
)
async def health():
    _, key, mdl = engine.resolve_config()
    return {
        "status": "ok",
        "service": "ashore-python-ai",
        "llm_configured": bool(key),
        "default_model": mdl,
        "knowledge_count": kb.count(),
    }


@app.post(
    "/ai/chat",
    response_model=ChatResponse,
    tags=["AI 考研智能体"],
    summary="小岸智能体对话",
    description="结合用户备考画像与考研知识库（RAG）进行问答，自动抽取可导入今日任务的行动清单。",
)
async def ai_chat(req: ChatRequest):
    result = await engine.chat(
        message=req.message,
        study_context=req.study_context,
        history=[h.model_dump() for h in req.history],
        api_key=YOUR_SECRET_HERE,
        base_url=req.base_url,
        model=req.model,
    )
    return ChatResponse(**result)


@app.get(
    "/ai/knowledge",
    tags=["考研知识库 (RAG)"],
    summary="查看全部考研知识库条目",
    description="列出当前本地知识库中保存的所有考研知识点与备考笔记。",
)
async def list_knowledge():
    items = kb.list_all()
    return {"status": "ok", "count": len(items), "items": items}


@app.post(
    "/ai/knowledge",
    tags=["考研知识库 (RAG)"],
    summary="新增考研知识库笔记",
    description="向考研知识库动态追加一条笔记，供小岸智能体在后续对话中检索引用。",
)
async def add_knowledge(req: KnowledgeAddRequest):
    total = kb.add_note(req.subject, req.title, req.content)
    return {"status": "ok", "knowledge_count": total}


@app.delete(
    "/ai/knowledge/{index}",
    tags=["考研知识库 (RAG)"],
    summary="删除指定考研知识库笔记",
    description="按索引删除知识库中对应条目。",
)
async def delete_knowledge(index: int):
    total = kb.delete_note(index)
    return {"status": "ok", "knowledge_count": total}


if __name__ == "__main__":
    import uvicorn

    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "8001"))
    uvicorn.run("main:app", host=host, port=port, reload=False)
