// Keep deployment configuration away from builds and disposable sessions.
export function localEnvironment(parent = process.env) {
  return Object.fromEntries(Object.entries(parent).filter(([key]) =>
    !/^(SPRING_|AEGISCARE_|GOOGLE_CLOUD_|GOOGLE_APPLICATION_|VITE_|SERVER_|MYSQL_|FLYWAY_|PORT$|JAVA_TOOL_OPTIONS$|JDK_JAVA_OPTIONS$|_JAVA_OPTIONS$|MAVEN_ARGS$|MAVEN_OPTS$|NODE_OPTIONS$|GIT_DIR$|GIT_WORK_TREE$|GIT_INDEX_FILE$)/i.test(key)));
}
