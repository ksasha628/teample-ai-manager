"use client";

import { useEffect, useState } from "react";
import { ProjectTodoBoard } from "@/components/project-todo-board";
import { ProgressBar } from "@/components/dashboard-ui";
import {
  getMyProjectDashboard,
  getTeamProjectDashboard,
} from "@/lib/api/dashboard";
import type {
  MyProjectDashboard,
  TeamProjectDashboard,
} from "@/types/dashboard";
import type { Project, MinutesSummary } from "@/types/minutes";

export function ProjectWorkspace({ project, minutes }: { project: Project; minutes: MinutesSummary[] }) {
  const id = project.id;
  const [myDashboard, setMyDashboard] = useState<MyProjectDashboard | null>(null);
  const [teamDashboard, setTeamDashboard] = useState<TeamProjectDashboard | null>(null);
  const [dashboardError, setDashboardError] = useState("");
  const [loadedDashboardId, setLoadedDashboardId] = useState("");

  useEffect(() => {
    if (!project || project.id !== id || project.status === "DELETED") return;
    const controller = new AbortController();

    void Promise.all([
      getMyProjectDashboard(id, controller.signal),
      getTeamProjectDashboard(id, controller.signal),
    ])
      .then(([mine, team]) => {
        setMyDashboard(mine);
        setTeamDashboard(team);
        setDashboardError("");
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) {
          setMyDashboard(null);
          setTeamDashboard(null);
          setDashboardError(
            error instanceof Error
              ? error.message
              : "프로젝트 대시보드를 불러오지 못했습니다."
          );
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoadedDashboardId(id);
      });

    return () => controller.abort();
  }, [id, project]);

  const reloadDashboards = async () => {
    setLoadedDashboardId("");
    setDashboardError("");

    try {
      const [mine, team] = await Promise.all([
        getMyProjectDashboard(id),
        getTeamProjectDashboard(id),
      ]);
      setMyDashboard(mine);
      setTeamDashboard(team);
    } catch (error) {
      setDashboardError(
        error instanceof Error
          ? error.message
          : "프로젝트 대시보드를 불러오지 못했습니다."
      );
    } finally {
      setLoadedDashboardId(id);
    }
  };

  const dashboardIsLoading = loadedDashboardId !== id;

  return (
    <section id="project-work" className="mb-8 space-y-6">
        {project.status === "DELETED" ? null : dashboardIsLoading ? (
          <PageLoading message="진행률을 불러오는 중..." embedded />
        ) : dashboardError ? (
          <PageError message={dashboardError} onRetry={reloadDashboards} embedded />
        ) : myDashboard && teamDashboard ? (
          <div className="space-y-6">
            <section className="rounded-xl border border-zinc-200 bg-zinc-50 p-5 sm:p-6 dark:border-zinc-700 dark:bg-zinc-900/60">
              <div className="mb-4 flex items-end justify-between gap-4">
                <div>
                  <h2 className="text-xl font-semibold">전체 진행률</h2>
                  <p className="mt-1 text-sm text-zinc-500">
                    프로젝트에 배정된 모든 팀원 업무를 기준으로 계산합니다.
                  </p>
                </div>
                <strong className="shrink-0 text-3xl tabular-nums">
                  {teamDashboard.progressRate}%
                </strong>
              </div>
              <ProgressBar value={teamDashboard.progressRate} />
              <p className="mt-2 text-right text-sm text-zinc-500">
                {teamDashboard.completedTodoCount}/{teamDashboard.totalTodoCount} 완료
              </p>
            </section>

            <section>
              <div className="mb-4 flex items-end justify-between gap-4">
                <div>
                  <h2 className="text-xl font-semibold">
                    내 진행 상황
                  </h2>
                  <p className="mt-1 text-sm text-zinc-500">
                    다음 목표: {myDashboard.totalTodoCount ? myDashboard.target : "등록된 목표 없음"}
                  </p>
                </div>
                <strong className="text-2xl">{myDashboard.progressRate}%</strong>
              </div>
              <ProgressBar value={myDashboard.progressRate} />
              <p className="mt-2 text-right text-sm text-zinc-500">
                {myDashboard.completedTodoCount}/{myDashboard.totalTodoCount} 완료
              </p>
            </section>

            <section>
              <h2 className="mb-4 text-xl font-semibold">팀원별 진행률</h2>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {teamDashboard.members.map((member) => (
                  <div
                    key={member.userId}
                    className="rounded-xl border border-zinc-200 p-4 dark:border-zinc-700"
                  >
                    <div className="mb-3 flex items-center justify-between gap-3">
                      <strong className="break-words">{member.memberName}</strong>
                      <span className="text-sm font-semibold">{member.progressRate}%</span>
                    </div>
                    <ProgressBar value={member.progressRate} />
                    <p className="mt-2 text-xs text-zinc-500">
                      완료 {member.completedTodoCount} · 진행 중 {member.pendingTodoCount}
                    </p>
                  </div>
                ))}
              </div>
            </section>

          </div>
        ) : null}
      <ProjectTodoBoard key={id} projectId={id} minutes={minutes}
        readOnly={project.status === "DELETED"} assignments={myDashboard?.todos ?? []}
        teamTodos={teamDashboard?.todos ?? []}
        onStatusChanged={() => { void reloadDashboards(); }} />
    </section>
  );
}

function PageLoading({
  message,
  embedded = false,
}: {
  message: string;
  embedded?: boolean;
}) {
  const content = (
    <p aria-live="polite" className="text-zinc-500">
      {message}
    </p>
  );

  return embedded ? (
    <div className="rounded-lg border border-zinc-200 p-8 text-center dark:border-zinc-700">
      {content}
    </div>
  ) : (
    <main className="flex flex-1 items-center justify-center px-4 py-12">{content}</main>
  );
}

function PageError({
  message,
  onRetry,
  embedded = false,
}: {
  message: string;
  onRetry?: () => void;
  embedded?: boolean;
}) {
  const content = (
    <div
      role="alert"
      className="w-full max-w-lg rounded-lg border border-red-200 bg-red-50 p-8 text-center dark:border-red-900 dark:bg-red-950"
    >
      <p className="text-sm text-red-600 dark:text-red-400">{message}</p>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="mt-4 rounded-lg border border-red-300 px-3 py-1.5 text-sm text-red-600 hover:bg-red-100 dark:border-red-800 dark:text-red-400 dark:hover:bg-red-900"
        >
          다시 시도
        </button>
      )}
    </div>
  );

  return embedded ? (
    <div className="flex justify-center">{content}</div>
  ) : (
    <main className="flex flex-1 items-center justify-center px-4 py-12">{content}</main>
  );
}
