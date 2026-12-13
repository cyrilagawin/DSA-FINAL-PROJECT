@echo off
setlocal

if not exist out mkdir out

echo ==================================================
echo [1/3] Compiling src and tests...
echo ==================================================
javac -d out src\*.java tests\EngineTestRunner.java tests\BenchmarkRunner.java
if errorlevel 1 (
    echo [ERROR] Compilation failed.
    exit /b 1
)

if /i "%~1"=="bench" goto run_bench

echo.
echo ==================================================
echo [2/3] Running Unit ^& Edge-Case Tests (-ea)...
echo ==================================================
java -ea -cp out EngineTestRunner
if errorlevel 1 (
    echo [ERROR] EngineTestRunner failed.
    exit /b 1
)

if /i "%~1"=="unit" goto done

:run_bench
echo.
echo ==================================================
echo [3/3] Running Performance Benchmarks...
echo ==================================================
java -cp out BenchmarkRunner
if errorlevel 1 (
    echo [ERROR] BenchmarkRunner failed.
    exit /b 1
)

:done
echo.
echo ==================================================
echo All requested runs completed successfully.
echo ==================================================
endlocal