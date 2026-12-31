@echo off
call "C:\Program Files\Microsoft Visual Studio\18\Community\VC\Auxiliary\Build\vcvars64.bat" >nul || exit /b 1
set flags=/nologo /std:c++20 /utf-8 /EHsc /MT /O2 /DNDEBUG /DWIN32 /D_WIN32 /DUNICODE /D_UNICODE /DNOMINMAX /DWIN32_LEAN_AND_MEAN /Isdk /Foobj\
if exist obj\wrapper.lib goto host
python hostsrc\wrapper.py || exit /b 1
cl %flags% /MP5 /DWRAPPING_CEF_SHARED /c @obj\wrap.rsp || exit /b 1
lib /nologo /OUT:obj\wrapper.lib obj\*.obj || exit /b 1
:host
if not exist hostsrc\webhub.cc exit /b 0
cl %flags% /LD /guard:cf hostsrc\webhub.cc /link /OUT:obj\webhub.dll /DYNAMICBASE /NXCOMPAT /guard:cf obj\wrapper.lib sdk\Release\libcef.lib advapi32.lib user32.lib shell32.lib shlwapi.lib winmm.lib version.lib ole32.lib comctl32.lib dbghelp.lib crypt32.lib
