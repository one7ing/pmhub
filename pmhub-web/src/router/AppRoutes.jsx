import { Suspense, lazy } from 'react'
import { Navigate, Route, Routes, useParams, useSearchParams } from 'react-router-dom'
import AppShell from '@/layout/AppShell'
import AuthGuard from './AuthGuard'
import { PageSkeleton } from '@/ui'

const Login = lazy(() => import('@/pages/Login'))
const Workbench = lazy(() => import('@/pages/Workbench'))
const Projects = lazy(() => import('@/pages/Projects'))
const ProjectDetail = lazy(() => import('@/pages/ProjectDetail'))
const WorkItems = lazy(() => import('@/pages/WorkItems'))
const Ledger = lazy(() => import('@/pages/Ledger'))
const Budget = lazy(() => import('@/pages/Budget'))
const Apply = lazy(() => import('@/pages/Apply'))
const ApplyDetail = lazy(() => import('@/pages/ApplyDetail'))
const ApprovalTypes = lazy(() => import('@/pages/apply/TypeList'))
const ApprovalFlowConfig = lazy(() => import('@/pages/apply/FlowConfig'))
const Outbox = lazy(() => import('@/pages/apply/Outbox'))
const DispatchTask = lazy(() => import('@/pages/apply/DispatchTask'))
const LandingTask = lazy(() => import('@/pages/project/LandingTask'))
const Notify = lazy(() => import('@/pages/Notify'))
const TestOverview = lazy(() => import('@/pages/test/Overview'))
const TestCases = lazy(() => import('@/pages/test/Cases'))
const TestCaseLibrary = lazy(() => import('@/pages/test/CaseLibrary'))
const TestCaseSettings = lazy(() => import('@/pages/test/CaseSettings'))
const TestPlans = lazy(() => import('@/pages/test/Plans'))
const TestPlanDetail = lazy(() => import('@/pages/test/PlanDetail'))
const TestPlanSettings = lazy(() => import('@/pages/test/PlanSettings'))
const TestExecute = lazy(() => import('@/pages/test/Execute'))
const TestReports = lazy(() => import('@/pages/test/Reports'))
const TestReportDetail = lazy(() => import('@/pages/test/ReportDetail'))
const TestReportTemplates = lazy(() => import('@/pages/test/ReportTemplates'))
const TestReportTemplateEdit = lazy(() => import('@/pages/test/ReportTemplateEdit'))
const SystemUsers = lazy(() => import('@/pages/system/Users'))
const SystemRoles = lazy(() => import('@/pages/system/Roles'))
const SystemDepts = lazy(() => import('@/pages/system/Depts'))
const SystemMenus = lazy(() => import('@/pages/system/Menus'))
const SystemSettings = lazy(() => import('@/pages/system/SystemSettings'))
const SystemFileCenter = lazy(() => import('@/pages/system/FileCenter'))
const SystemTaskCenter = lazy(() => import('@/pages/system/TaskCenter'))
const MonitorCenter = lazy(() => import('@/pages/monitor/MonitorCenter'))
const ServiceDetailPage = lazy(() => import('@/pages/monitor/ServiceDetailPage'))
const AlertBoardPage = lazy(() => import('@/pages/monitor/alerts/AlertBoardPage'))
const Profile = lazy(() => import('@/pages/Profile'))
const Styleguide = lazy(() => import('@/pages/Styleguide'))
const NotFound = lazy(() => import('@/pages/NotFound'))

const wrap = (node) => (
  <Suspense fallback={<PageSkeleton />}>
    {node}
  </Suspense>
)

function LedgerRedirect() {
  const { projectId } = useParams()
  const [sp] = useSearchParams()
  const qs = new URLSearchParams(sp)
  qs.set('tab', 'ledger')
  return <Navigate to={`/projects/${projectId}?${qs.toString()}`} replace />
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={wrap(<Login />)} />

      <Route
        element={
          <AuthGuard>
            <AppShell />
          </AuthGuard>
        }
      >
        <Route index element={wrap(<Workbench />)} />
        <Route path="projects" element={wrap(<Projects />)} />
        <Route path="projects/:projectId" element={wrap(<ProjectDetail />)} />
        <Route path="work-items" element={wrap(<WorkItems />)} />
        <Route path="tasks" element={<Navigate to="/work-items" replace />} />
        <Route path="ledger" element={wrap(<Ledger />)} />
        {/* 旧台账详情审批页已下线：统一进入项目详情的「台账」页签 */}
        <Route path="ledger/:projectId" element={<LedgerRedirect />} />
        <Route path="budget" element={wrap(<Budget />)} />
        {/* 任务排期（甘特图/依赖）已下线 */}
        <Route path="schedule" element={<Navigate to="/projects" replace />} />
        {/* 以下模块已下线（对标 ONES 改造时删除），旧链接统一回到项目列表 */}
        <Route path="changes" element={<Navigate to="/projects" replace />} />
        <Route path="achievements" element={<Navigate to="/projects" replace />} />
        <Route path="reviews" element={<Navigate to="/projects" replace />} />
        <Route path="analytics" element={<Navigate to="/projects" replace />} />
        <Route path="cockpit" element={<Navigate to="/projects" replace />} />
        <Route path="apply" element={wrap(<Apply />)} />
        <Route path="apply/flow" element={wrap(<ApprovalTypes />)} />
        <Route path="apply/flow/:flowKey" element={wrap(<ApprovalFlowConfig />)} />
        <Route path="apply/outbox" element={wrap(<Outbox />)} />
        <Route path="apply/dispatch-tasks" element={wrap(<DispatchTask />)} />
        <Route path="apply/:id" element={wrap(<ApplyDetail />)} />
        <Route path="project/landing-tasks" element={wrap(<LandingTask />)} />
        <Route path="notify" element={wrap(<Notify />)} />
        <Route path="test" element={<Navigate to="/test/overview" replace />} />
        <Route path="test/overview" element={wrap(<TestOverview />)} />
        <Route path="test/cases" element={wrap(<TestCases />)} />
        <Route path="test/cases/:libId" element={wrap(<TestCaseLibrary />)} />
        <Route path="test/cases/:libId/settings/:tab" element={wrap(<TestCaseSettings />)} />
        <Route path="test/plans" element={wrap(<TestPlans />)} />
        <Route path="test/plans/:planId" element={wrap(<TestPlanDetail />)} />
        <Route path="test/plans/:planId/settings/:tab" element={wrap(<TestPlanSettings />)} />
        <Route path="test/plans/:planId/execute/:planCaseId" element={wrap(<TestExecute />)} />
        <Route path="test/reports" element={wrap(<TestReports />)} />
        <Route path="test/reports/templates" element={wrap(<TestReportTemplates />)} />
        <Route path="test/reports/templates/:id/edit" element={wrap(<TestReportTemplateEdit />)} />
        <Route path="test/reports/:reportId" element={wrap(<TestReportDetail />)} />
        <Route path="system/users" element={wrap(<SystemUsers />)} />
        <Route path="system/roles" element={wrap(<SystemRoles />)} />
        <Route path="system/depts" element={wrap(<SystemDepts />)} />
        <Route path="system/menus" element={wrap(<SystemMenus />)} />
        <Route path="system/settings" element={wrap(<SystemSettings />)} />
        <Route path="system/files" element={wrap(<SystemFileCenter />)} />
        <Route path="system/task-center" element={wrap(<SystemTaskCenter />)} />
        <Route path="monitor" element={wrap(<MonitorCenter />)} />
        <Route path="monitor/alerts" element={wrap(<AlertBoardPage />)} />
        <Route path="monitor/services/:serviceName" element={wrap(<ServiceDetailPage />)} />
                <Route path="profile" element={wrap(<Profile />)} />
        <Route path="profile/files" element={wrap(<Profile />)} />
        {import.meta.env.DEV && <Route path="styleguide" element={wrap(<Styleguide />)} />}
        <Route path="404" element={wrap(<NotFound />)} />
        <Route path="*" element={<Navigate to="/404" replace />} />
      </Route>
    </Routes>
  )
}
