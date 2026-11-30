import { Route, Routes } from 'react-router-dom'
import { Layout } from './components/Layout'
import { AppsPage } from './pages/AppsPage'
import { ContainersPage } from './pages/ContainersPage'
import { PipelineEditorPage } from './pages/PipelineEditorPage'
import { PipelinesPage } from './pages/PipelinesPage'
import { ProjectPage } from './pages/ProjectPage'
import { ProjectsPage } from './pages/ProjectsPage'
import { RunDetailPage } from './pages/RunDetailPage'
import { RunsPage } from './pages/RunsPage'
import { TemplateEditorPage } from './pages/TemplateEditorPage'
import { TemplatesPage } from './pages/TemplatesPage'

export function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<ProjectsPage />} />
        <Route path="projects/:id" element={<ProjectPage />} />
        <Route path="pipelines" element={<PipelinesPage />} />
        <Route path="templates" element={<TemplatesPage />} />
        <Route path="templates/:name" element={<TemplateEditorPage />} />
        <Route path="pipelines/:id" element={<PipelineEditorPage />} />
        <Route path="runs" element={<RunsPage />} />
        <Route path="runs/:runId" element={<RunDetailPage />} />
        <Route path="containers" element={<ContainersPage />} />
        <Route path="apps" element={<AppsPage />} />
      </Route>
    </Routes>
  )
}
