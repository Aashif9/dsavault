export interface UserProfile {
  id: string;
  email: string;
  displayName: string;
  preferredAiModel: string;
  apiTokenPrefix?: string | null;
  hasGeminiApiKey?: boolean;
}

export interface TopicTag {
  id: string;
  name: string;
  slug: string;
  source: string;
}

export interface TopicMeta {
  id: string;
  name: string;
  slug: string;
  description: string;
  whenToUse: string;
  howToRecognize: string;
}

export interface ProblemSummary {
  id: string;
  leetcodeId: number | null;
  title: string;
  titleSlug: string;
  url: string;
  difficulty: string;
  topics: TopicTag[];
  detectedApproach: string | null;
  dsaPattern: string | null;
  primaryLanguage: string;
  analysisStatus: string;
  revisionStatus: string;
  bookmarked: boolean;
  difficult: boolean;
  submissionCount: number;
  lastSubmittedAt: string | null;
  lastRevisedAt: string | null;
  nextRevisionAt: string | null;
}

export interface Submission {
  id: string;
  leetcodeSubmissionId: string;
  language: string;
  status: string;
  runtime: string | null;
  memory: string | null;
  sourceCode: string | null;
  submittedAt: string | null;
}

export interface CodeAnalysis {
  id: string;
  submissionId: string;
  status: string;
  aiModel: string | null;
  analysisVersion: number;
  problemUnderstanding: string | null;
  detectedApproach: string | null;
  secondaryTechnique: string | null;
  dataStructuresUsed: string | null;
  dsaPattern: string | null;
  intuition: string | null;
  stepByStep: string | null;
  whyItWorks: string | null;
  bruteForce: string | null;
  isOptimal?: boolean | null;
  optimizedApproach: string | null;
  timeComplexity: string | null;
  timeComplexityExplanation: string | null;
  spaceComplexity: string | null;
  spaceComplexityExplanation: string | null;
  edgeCases: string | null;
  codeWalkthrough: string | null;
  commonMistakes: string | null;
  revisionSummary: string | null;
  relatedPatterns: string | null;
  errorMessage: string | null;
  analyzedAt: string | null;
}

export interface RevisionRecord {
  id: string;
  status: string;
  notes: string | null;
  revisedAt: string;
}

export interface RelatedProblem {
  id: string;
  leetcodeId: number | null;
  title: string;
  titleSlug: string;
  difficulty: string;
  detectedApproach: string | null;
  timeComplexity: string | null;
}

export interface ProblemDetail {
  id: string;
  leetcodeId: number | null;
  title: string;
  titleSlug: string;
  url: string;
  difficulty: string;
  primarySubmissionId: string | null;
  revisionStatus: string;
  bookmarked: boolean;
  difficult: boolean;
  revisionCount: number;
  lastRevisedAt: string | null;
  nextRevisionAt: string | null;
  topics: TopicTag[];
  submissions: Submission[];
  analysis: CodeAnalysis | null;
  personalNotes: string;
  revisionHistory: RevisionRecord[];
  relatedProblems: RelatedProblem[];
}

export interface DashboardData {
  totalImportedProblems: number;
  totalAcceptedSolutions: number;
  totalUniqueProblems: number;
  totalAnalyzedProblems: number;
  pendingAiAnalyses: number;
  failedAiAnalyses: number;
  identifiedDsaPatterns: number;
  problemsRequiringRevision: number;
  difficultProblemsCount: number;
  problemsWithMultipleAccepted: number;
  revisionCompletionRate: number;
  connectedUsername: string | null;
  topicDistribution: { name: string; slug: string; count: number }[];
  patternFrequency: { pattern: string; count: number }[];
  lowCoverageTopics: { name: string; slug: string; count: number }[];
  recentlyImported: ProblemSummary[];
  recentlyRevised: ProblemSummary[];
}

export interface ImportJob {
  id: string;
  leetcodeUsername: string | null;
  sourceType: string;
  status: string;
  profileVerified: boolean;
  profileTotalSolved: number;
  problemsDiscovered: number;
  problemsImported: number;
  submissionsDiscovered: number;
  acceptedSubmissions: number;
  javaSubmissions: number;
  codesExtracted: number;
  analysesCompleted: number;
  analysesFailed: number;
  pendingAnalyses: number;
  stages?: {
    stageA: string;
    stageB: string;
    stageC: string;
    stageD: string;
    stageE: string;
    stageF: string;
  };
  errorMessage: string | null;
  requiresExtensionForHistory: boolean;
  guidanceMessage: string | null;
  startedAt: string;
  completedAt: string | null;
}

export interface ApproachGroup {
  patternName: string;
  slug: string;
  problemCount: number;
  description: string;
  whenToUse: string;
  howToRecognize: string;
  problems: ProblemSummary[];
}

export interface RevisionCollection {
  id: string;
  name: string;
  description: string | null;
  problemCount: number;
  problemIds: string[];
  updatedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface LatestSubmissionResult {
  status: string;
  duplicateDetected: boolean;
  problemId: string;
  submissionId: string;
  leetcodeSubmissionId: string;
  leetcodeId: number | null;
  title: string;
  titleSlug: string;
  language: string;
  hasSourceCode: boolean;
  analysisStatus: string;
  synchronizedAt: string;
  message: string;
}
