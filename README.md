# Black Duck C/C++ Plugin

Jenkins 작업 내에서 BlackDuck BlackDuck-C-C++ 유틸리티(`blackduck-c-cpp`)를 호출하는 플러그인입니다.
Freestyle/파이프라인 모두에서 사용할 수 있으며, Jenkins 시스템 설정에 입력한 Black Duck 서버 정보와 CLI 경로를 재사용하여 반복 설정 부담을 줄입니다.

## 주요 기능
- Jenkins 전역 설정에서 Black Duck URL 및 `blackduck-c-cpp` 실행 파일 경로 관리
- Freestyle 빌드 스텝 UI를 통해 프로젝트 메타데이터, 빌드/출력 디렉터리, 추가 인자 등의 옵션 제공
- Jenkins Credentials 플러그인을 사용한 Black Duck API Token 마스킹 처리
- 파이프라인 `blackduckCppScanner` 스텝 심볼 지원
- `--skip_build`, `--verbose`, `--offline`, `--insecure` 등 C/C++ 유틸리티 옵션 토글

## 요구 사항
- Jenkins 2.516.3 이상
- 컨트롤러 또는 사용 중인 에이전트에 설치된 `blackduck-c-cpp` CLI
- Black Duck 서버와 API Token
- Credentials 플러그인 (Jenkins 기본 번들)

## 설치
1. Jenkins 관리 → 플러그인 관리에서 HPI를 업로드하거나, 로컬에서 `mvn hpi:run`으로 테스트 후 빌드한 HPI를 배포합니다.
2. 설치 후 Jenkins를 재시작하면 “Black Duck C/C++” 시스템 설정 섹션과 “Black Duck C/C++ Scan” 빌드 스텝이 활성화됩니다.

## 전역 설정
1. **Jenkins 관리 → 시스템 설정** 이동
2. **Black Duck C/C++** 섹션에서 아래 항목을 입력
   - **Black Duck URL**: 예 `https://blackduck.example.com`
   - **Executable Path**: Jenkins가 CLI를 찾을 수 있는 절대 경로 (예 `/opt/synopsys/blackduck/bin/blackduck-c-cpp`). 비워두면 PATH 내 `blackduck-c-cpp`를 사용합니다.

## Freestyle 잡 구성
1. 작업 구성에서 **빌드 단계 추가 → Black Duck C/C++ Scan** 선택
2. 필수 입력
   - Project Name / Project Version
   - Black Duck API Token Credential (Plain String 형태 권장)
   - Build Directory (`blackduck-c-cpp`의 `--build_dir`)
3. 선택 입력
   - Build Command, Code Location Name, Config File Path, Output Directory
   - Additional Arguments: Raw CLI 인자를 공백으로 구분하여 입력 (`--detect_policy_check false` 등)
   - Skip Build, Verbose, Insecure SSL, Offline Mode 체크박스

빌드 시 플러그인은 Jenkins 환경 변수를 확장해 CLI 명령을 구성하고, 실패 시 `AbortException`으로 빌드를 중단합니다.

## 파이프라인 사용 예
```groovy
pipeline {
  agent any
  environment {
    BUILD_DIR = "build"
  }
  stages {
    stage('Black Duck Scan') {
      steps {
        blackduckCppScanner(
          projectName: 'example-app',
          projectVersion: env.BUILD_NUMBER,
          credentialsId: 'blackduck-api-token',
          buildDirectory: env.BUILD_DIR,
          buildCommand: 'cmake --build .',
          codeLocationName: "example-app-${env.BUILD_NUMBER}",
          skipBuild: false,
          verbose: true,
          additionalArguments: '--detect_policy_check true'
        )
      }
    }
  }
}
```

## 문제 해결
- **CLI not found**: Jenkins 에이전트 또는 컨트롤러에 `blackduck-c-cpp`가 설치되어 있고 실행 권한이 있는지 확인하세요.
- **401 Unauthorized**: 선택한 Credentials가 Black Duck API Token인지 검증하고 만료 여부를 확인하세요.
- **네트워크 오류**: `--offline` 옵션으로 로컬 분석만 수행할 수 있으나, 업로드가 필요하다면 Jenkins 에이전트에서 Black Duck 서버에 접근 가능한지 테스트하세요.
- 콘솔 로그에 `[BlackDuck C/C++] Executing command:` 이후 인자를 출력하므로, 실패 시 해당 명령을 복사해 로컬에서 재현할 수 있습니다 (API Token은 마스킹됩니다).

## 이슈 및 기여
- 버그 또는 기능 요청은 이 저장소의 이슈 트래커에 등록해주세요.
- Pull Request 전에는 [CONTRIBUTING](https://github.com/jenkinsci/.github/blob/master/CONTRIBUTING.md)을 참고 바랍니다.

## 라이선스
MIT License. 상세 내용은 [LICENSE.md](LICENSE.md)를 확인하세요.
